package dev.qborder.argon.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.util.concurrent.ScheduledFuture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.DetectedVersion;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.players.NameAndId;
import dev.qborder.argon.cfg.ArgonLog;

public final class FastPinger {
    private static final long CACHE_TTL_MS = 15_000L;
    private static final int CONNECT_TIMEOUT_MS = 3_000;
    private static final long ACTIVE_TIMEOUT_MS = 5_000L;
    private static final long DEADLINE_MS = 8_000L;
    private static final long RETRY_DELAY_MS = 150L;
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_PACKET_BYTES = 2 * 1024 * 1024;
    private static final int FALLBACK_PROTOCOL = DetectedVersion.tryDetectVersion().protocolVersion();
    private static final AtomicInteger THREAD_ID = new AtomicInteger();

    private static final EventLoopGroup LOOP = new NioEventLoopGroup(4, r -> {
        Thread t = new Thread(r, "argon-ping-" + THREAD_ID.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    private static final ConcurrentHashMap<String, CachedPing> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, CompletableFuture<PingResult>> IN_FLIGHT = new ConcurrentHashMap<>();

    private FastPinger() {
    }

    public enum Phase {
        STATUS,
        COMPLETE
    }

    public record PingResult(
        Component motd,
        int online,
        int max,
        String version,
        int protocol,
        long pingMs,
        ServerStatus.Favicon favicon,
        List<NameAndId> sample,
        boolean playersPresent,
        Phase phase
    ) {
    }

    public record CachedPing(PingResult result, long savedAt) {
        public boolean isFresh() {
            return System.currentTimeMillis() - this.savedAt < CACHE_TTL_MS;
        }
    }

    public static CachedPing getCached(final String key) {
        return CACHE.get(key);
    }

    public static void putCached(final String key, final PingResult result) {
        CACHE.put(key, new CachedPing(result, System.currentTimeMillis()));
    }

    public static void clearCache() {
        CACHE.clear();
        SrvCache.clear();
    }

    public static CompletableFuture<PingResult> pingWithRetry(
        final String key,
        final String host,
        final int port,
        final Runnable onRetry,
        final Consumer<PingResult> listener
    ) {
        return IN_FLIGHT.computeIfAbsent(key, k -> {
            CompletableFuture<PingResult> out = new CompletableFuture<>();
            attemptPing(host, port, 1, onRetry, listener, out);
            return out.whenComplete((ignored, err) -> IN_FLIGHT.remove(k));
        });
    }

    private static void attemptPing(
        final String host,
        final int port,
        final int attempt,
        final Runnable onRetry,
        final Consumer<PingResult> listener,
        final CompletableFuture<PingResult> out
    ) {
        if (out.isDone()) {
            return;
        }
        pingOnce(host, port, listener).whenComplete((result, err) -> {
            if (err == null) {
                out.complete(result);
                return;
            }
            if (attempt >= MAX_ATTEMPTS) {
                out.completeExceptionally(err instanceof CompletionException ? err : new CompletionException(err));
                return;
            }
            onRetry.run();
            long backoff = RETRY_DELAY_MS * attempt;
            LOOP.schedule(() -> attemptPing(host, port, attempt + 1, onRetry, listener, out), backoff, TimeUnit.MILLISECONDS);
        });
    }

    public static CompletableFuture<PingResult> pingOnce(
        final String host,
        final int port,
        final Consumer<PingResult> listener
    ) {
        if (LOOP.isShutdown()) {
            return CompletableFuture.failedFuture(new IllegalStateException("ping loop shut down"));
        }
        CompletableFuture<PingResult> future = new CompletableFuture<>();
        SrvCache.resolveAsync(host, port).whenComplete((endpoint, resolveErr) -> {
            if (future.isDone()) {
                return;
            }
            if (resolveErr != null) {
                future.completeExceptionally(resolveErr);
                return;
            }
            String targetHost = endpoint.host();
            int targetPort = endpoint.port();
            Bootstrap bootstrap = new Bootstrap()
                .group(LOOP)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MS)
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.AUTO_READ, true)
                .handler(new ChannelInitializer<Channel>() {
                    @Override
                    protected void initChannel(final Channel ch) {
                        ch.pipeline().addLast(new PingChannelHandler(future, targetHost, targetPort, listener));
                    }
                });

            ChannelFuture connectFuture = bootstrap.connect(SrvCache.unresolved(endpoint));
            connectFuture.addListener((ChannelFutureListener) f -> {
                if (!f.isSuccess()) {
                    future.completeExceptionally(f.cause());
                }
            });

            ScheduledFuture<?> deadline = LOOP.schedule(() -> {
                if (!future.isDone()) {
                    future.completeExceptionally(new TimeoutException("ping deadline exceeded"));
                    connectFuture.channel().close();
                }
            }, DEADLINE_MS, TimeUnit.MILLISECONDS);

            future.whenComplete((ignored, err) -> deadline.cancel(false));
        });
        return future;
    }

    private static PingResult parseStatus(final String json, final long pingMs, final Phase phase) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        Component motd = parseMotd(root);

        JsonObject versionObj = root.has("version") && root.get("version").isJsonObject()
            ? root.getAsJsonObject("version")
            : null;
        String version = versionObj != null && versionObj.has("name") && !versionObj.get("name").isJsonNull()
            ? versionObj.get("name").getAsString()
            : "";
        int protocol = versionObj != null && versionObj.has("protocol") && !versionObj.get("protocol").isJsonNull()
            ? versionObj.get("protocol").getAsInt()
            : 0;

        JsonObject players = root.has("players") && root.get("players").isJsonObject()
            ? root.getAsJsonObject("players")
            : null;
        int online = players != null && players.has("online") && !players.get("online").isJsonNull()
            ? players.get("online").getAsInt()
            : 0;
        int max = players != null && players.has("max") && !players.get("max").isJsonNull()
            ? players.get("max").getAsInt()
            : 0;

        List<NameAndId> sample = new ArrayList<>();
        if (players != null && players.has("sample") && players.get("sample").isJsonArray()) {
            JsonArray arr = players.getAsJsonArray("sample");
            for (JsonElement element : arr) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject playerObj = element.getAsJsonObject();
                String rawId = playerObj.has("id") && !playerObj.get("id").isJsonNull()
                    ? playerObj.get("id").getAsString()
                    : null;
                UUID id;
                try {
                    id = rawId != null ? UUID.fromString(rawId) : UUID.randomUUID();
                } catch (IllegalArgumentException ignored) {
                    id = UUID.randomUUID();
                }
                String name = playerObj.has("name") && !playerObj.get("name").isJsonNull()
                    ? playerObj.get("name").getAsString()
                    : "";
                sample.add(new NameAndId(id, name));
            }
        }

        ServerStatus.Favicon favicon = null;
        if (root.has("favicon") && !root.get("favicon").isJsonNull()) {
            favicon = ServerStatus.Favicon.CODEC
                .parse(JsonOps.INSTANCE, root.get("favicon"))
                .result()
                .orElse(null);
        }

        return new PingResult(motd, online, max, version, protocol, pingMs, favicon, sample, players != null, phase);
    }

    private static Component parseMotd(final JsonObject root) {
        try {
            JsonElement desc = root.get("description");
            if (desc == null || desc.isJsonNull()) {
                return Component.empty();
            }
            return ComponentSerialization.CODEC
                .parse(JsonOps.INSTANCE, desc)
                .result()
                .orElse(Component.empty());
        } catch (Exception e) {
            ArgonLog.dev("motd parse failed: {}", e.getMessage());
            return Component.empty();
        }
    }

    private static int readVarInt(final ByteBuf buf) {
        int val = 0;
        int shift = 0;
        while (true) {
            if (!buf.isReadable()) {
                return -1;
            }
            byte b = buf.readByte();
            val |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return val;
            }
            shift += 7;
            if (shift >= 35) {
                throw new IllegalArgumentException("varint too long");
            }
        }
    }

    private static int varIntSize(final int value) {
        int v = value;
        int size = 1;
        while ((v & -128) != 0) {
            v >>>= 7;
            size++;
        }
        return size;
    }

    private static void writeVarInt(final ByteBuf buf, final int value) {
        int v = value;
        while ((v & -128) != 0) {
            buf.writeByte((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        buf.writeByte(v);
    }

    private static int currentProtocol() {
        try {
            return ViaBridge.targetProtocol();
        } catch (Throwable ignored) {
            return FALLBACK_PROTOCOL;
        }
    }

    private static final class PingChannelHandler extends ChannelInboundHandlerAdapter {
        private final CompletableFuture<PingResult> future;
        private final String host;
        private final int port;
        private final Consumer<PingResult> listener;
        private ByteBuf cumulation;
        private long pingStartNs;
        private PingResult earlyResult;
        private ScheduledFuture<?> timeout;

        PingChannelHandler(
            final CompletableFuture<PingResult> future,
            final String host,
            final int port,
            final Consumer<PingResult> listener
        ) {
            this.future = future;
            this.host = host;
            this.port = port;
            this.listener = listener;
        }

        @Override
        public void channelActive(final ChannelHandlerContext ctx) {
            this.timeout = ctx.executor().schedule(() -> {
                if (!this.future.isDone()) {
                    this.future.completeExceptionally(new TimeoutException("ping timeout"));
                    ctx.close();
                }
            }, ACTIVE_TIMEOUT_MS, TimeUnit.MILLISECONDS);

            ByteBuf combined = buildInitialPackets(ctx.alloc(), this.host, this.port);
            ctx.writeAndFlush(combined);
        }

        @Override
        public void channelRead(final ChannelHandlerContext ctx, final Object msg) {
            ByteBuf in = (ByteBuf) msg;
            try {
                if (this.cumulation == null) {
                    this.cumulation = ctx.alloc().buffer(Math.max(256, in.readableBytes()));
                }
                if (this.cumulation.readableBytes() + in.readableBytes() > MAX_PACKET_BYTES) {
                    this.future.completeExceptionally(new IOException("status packet too large"));
                    ctx.close();
                    return;
                }
                this.cumulation.writeBytes(in);
            } finally {
                in.release();
            }

            while (this.cumulation != null && this.cumulation.isReadable()) {
                this.cumulation.markReaderIndex();
                int packetLen;
                try {
                    packetLen = readVarInt(this.cumulation);
                } catch (IllegalArgumentException e) {
                    this.future.completeExceptionally(e);
                    ctx.close();
                    return;
                }
                if (packetLen < 0) {
                    this.cumulation.resetReaderIndex();
                    return;
                }
                if (packetLen > MAX_PACKET_BYTES) {
                    this.future.completeExceptionally(new IOException("status packet exceeds max size"));
                    ctx.close();
                    return;
                }
                if (this.cumulation.readableBytes() < packetLen) {
                    this.cumulation.resetReaderIndex();
                    return;
                }
                ByteBuf packet = this.cumulation.readSlice(packetLen);
                handlePacket(ctx, packet);
                if (!ctx.channel().isOpen()) {
                    return;
                }
            }
        }

        private void handlePacket(final ChannelHandlerContext ctx, final ByteBuf packet) {
            int id = readVarInt(packet);
            if (id == 0) {
                int jsonLen = readVarInt(packet);
                if (jsonLen < 0 || packet.readableBytes() < jsonLen) {
                    this.future.completeExceptionally(new IOException("invalid status json length"));
                    ctx.close();
                    return;
                }
                String statusJson = packet.toString(packet.readerIndex(), jsonLen, StandardCharsets.UTF_8);
                packet.skipBytes(jsonLen);

                PingResult early = parseStatus(statusJson, -1L, Phase.STATUS);
                this.earlyResult = early;
                this.listener.accept(early);

                this.pingStartNs = System.nanoTime();
                ctx.writeAndFlush(buildPingPacket(ctx.alloc(), this.pingStartNs));
            } else if (id == 1) {
                if (packet.readableBytes() < 8) {
                    this.future.completeExceptionally(new IOException("truncated pong packet"));
                    ctx.close();
                    return;
                }
                packet.readLong();
                long pingMs = Math.max(0L, (System.nanoTime() - this.pingStartNs) / 1_000_000L);
                PingResult base = this.earlyResult;
                if (base == null) {
                    this.future.completeExceptionally(new IOException("pong before status"));
                    ctx.close();
                    return;
                }
                PingResult complete = new PingResult(
                    base.motd(),
                    base.online(),
                    base.max(),
                    base.version(),
                    base.protocol(),
                    pingMs,
                    base.favicon(),
                    base.sample(),
                    base.playersPresent(),
                    Phase.COMPLETE
                );
                cancelTimeout();
                this.listener.accept(complete);
                this.future.complete(complete);
                ctx.close();
            }
        }

        @Override
        public void channelInactive(final ChannelHandlerContext ctx) {
            cancelTimeout();
            releaseCumulation();
            if (!this.future.isDone()) {
                this.future.completeExceptionally(new IOException("channel closed"));
            }
        }

        @Override
        public void handlerRemoved(final ChannelHandlerContext ctx) {
            cancelTimeout();
            releaseCumulation();
        }

        @Override
        public void exceptionCaught(final ChannelHandlerContext ctx, final Throwable cause) {
            cancelTimeout();
            if (!this.future.isDone()) {
                this.future.completeExceptionally(cause);
            }
            ctx.close();
        }

        private void cancelTimeout() {
            if (this.timeout != null) {
                this.timeout.cancel(false);
                this.timeout = null;
            }
        }

        private void releaseCumulation() {
            if (this.cumulation != null) {
                this.cumulation.release();
                this.cumulation = null;
            }
        }

        private static ByteBuf buildInitialPackets(final ByteBufAllocator alloc, final String host, final int port) {
            byte[] hostBytes = host.getBytes(StandardCharsets.UTF_8);
            int protocol = currentProtocol();
            int handshakeBodyLen = 1 + varIntSize(protocol) + varIntSize(hostBytes.length) + hostBytes.length + 2 + 1;
            int totalCap = varIntSize(handshakeBodyLen) + handshakeBodyLen + 2;
            ByteBuf out = alloc.buffer(totalCap);
            writeVarInt(out, handshakeBodyLen);
            writeVarInt(out, 0);
            writeVarInt(out, protocol);
            writeVarInt(out, hostBytes.length);
            out.writeBytes(hostBytes);
            out.writeShort(port);
            writeVarInt(out, 1);
            out.writeByte(1);
            out.writeByte(0);
            return out;
        }

        private static ByteBuf buildPingPacket(final ByteBufAllocator alloc, final long timestamp) {
            ByteBuf out = alloc.buffer(10);
            out.writeByte(9);
            out.writeByte(1);
            out.writeLong(timestamp);
            return out;
        }
    }
}
