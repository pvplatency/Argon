package dev.qborder.argon.mixin;

import dev.qborder.argon.cfg.ArgonFeatures;
import dev.qborder.argon.net.FastPinger;
import dev.qborder.argon.net.ServerIconSaver;
import dev.qborder.argon.net.SrvCache;
import dev.qborder.argon.net.ViaBridge;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.DetectedVersion;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.server.players.NameAndId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerStatusPinger.class, priority = 1500)
public abstract class ServerStatusPingerMixin {
    @Unique
    private static List<Component> argon$buildPlayerList(final FastPinger.PingResult status) {
        List<NameAndId> sample = status.sample();
        List<Component> list = new ArrayList<>(sample.size() + 1);
        for (int i = 0, n = sample.size(); i < n; i++) {
            NameAndId profile = sample.get(i);
            list.add(profile.equals(MinecraftServer.ANONYMOUS_PLAYER_PROFILE)
                ? Component.translatable("multiplayer.status.anonymous_player")
                : Component.literal(profile.name()));
        }
        if (sample.size() < status.online()) {
            list.add(Component.translatable("multiplayer.status.and_more", status.online() - sample.size()));
        }
        return list;
    }

    @Unique
    private static void argon$applyStatus(final ServerData entry, final FastPinger.PingResult status, final Runnable saver) {
        entry.motd = status.motd();

        if (status.playersPresent()) {
            entry.status = ServerStatusPinger.formatPlayerCount(status.online(), status.max());
            entry.players = new ServerStatus.Players(status.max(), status.online(), status.sample());
            entry.playerList = status.sample().isEmpty() ? List.of() : argon$buildPlayerList(status);
        } else {
            entry.status = Component.translatable("multiplayer.status.unknown").withStyle(ChatFormatting.DARK_GRAY);
        }

        if (status.version().isEmpty()) {
            entry.version = Component.translatable("multiplayer.status.old");
            entry.protocol = 0;
        } else {
            entry.version = Component.literal(status.version());
            try {
                int targetProtocol = ViaBridge.targetProtocol();
                entry.protocol = targetProtocol == status.protocol()
                    ? DetectedVersion.tryDetectVersion().protocolVersion()
                    : status.protocol();
            } catch (Throwable ignored) {
                entry.protocol = status.protocol();
            }
        }

        ViaBridge.applyTranslatingVersion(entry);
        ServerIconSaver.apply(entry, status.favicon(), saver);
    }

    @Inject(method = "pingServer", at = @At("HEAD"), cancellable = true)
    private void argon$pingServer(
        final ServerData entry,
        final Runnable saver,
        final Runnable pingCallback,
        final EventLoopGroupHolder backend,
        final CallbackInfo ci
    ) {
        if (!ArgonFeatures.FAST_SERVER_LIST.isEnabled()) {
            return;
        }
        ci.cancel();

        String key = entry.ip;
        FastPinger.CachedPing cached = FastPinger.getCached(key);
        if (cached != null && cached.isFresh()) {
            FastPinger.PingResult status = cached.result();
            entry.ping = status.pingMs();
            argon$applyStatus(entry, status, saver);
        } else {
            entry.motd = Component.translatable("multiplayer.status.pinging");
            entry.ping = -1L;
            entry.playerList = Collections.emptyList();
        }

        SrvCache.Endpoint addr = SrvCache.parseAddress(key);
        if (addr.host().isEmpty()) {
            entry.motd = Component.translatable("multiplayer.status.cannot_connect").withColor(-65536);
            entry.status = CommonComponents.EMPTY;
            entry.ping = -1L;
            return;
        }

        FastPinger.pingWithRetry(
            key,
            addr.host(),
            addr.port(),
            () -> {
                entry.motd = Component.translatable("argon.server_list.retrying").withStyle(ChatFormatting.YELLOW);
                entry.ping = -1L;
            },
            status -> {
                if (status.phase() == FastPinger.Phase.STATUS) {
                    argon$applyStatus(entry, status, saver);
                    pingCallback.run();
                } else if (status.phase() == FastPinger.Phase.COMPLETE) {
                    FastPinger.putCached(key, status);
                    entry.ping = status.pingMs();
                    pingCallback.run();
                }
            }
        ).exceptionally(err -> {
            entry.motd = Component.translatable("multiplayer.status.cannot_connect").withColor(-65536);
            entry.status = CommonComponents.EMPTY;
            entry.ping = -1L;
            return null;
        });
    }
}
