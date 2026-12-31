package dev.qborder.argon.pregen;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.chunks.engine.ChunkEngine;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class BatchPregen {
    public enum State { RUNNING, STOPPING, COMPLETED, STOPPED, FAILED }

    private final ServerLevel level;
    private final ChunkBatchPlan plan;
    private final PregenSaveFile saveFile;
    private final int sizeBlocks;
    private final int centerX;
    private final int centerZ;
    private final int batchSizeBlocks;
    private final int threads;
    private final PregenConfig.Depth depth;
    private final boolean skipExisting;
    private final boolean releaseEachBatch;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicInteger completedBatches = new AtomicInteger();
    private final AtomicInteger completedChunks = new AtomicInteger();
    private final AtomicInteger skippedChunks = new AtomicInteger();
    private final AtomicInteger currentBatchIdx = new AtomicInteger();
    private final AtomicInteger currentMinX = new AtomicInteger();
    private final AtomicInteger currentMinZ = new AtomicInteger();
    private final AtomicLong recentWindowStartNs = new AtomicLong();
    private final AtomicInteger recentWindowChunks = new AtomicInteger();
    private final long startedMs = System.currentTimeMillis();
    private volatile State state = State.RUNNING;
    private volatile double recentCps;
    private volatile Thread runnerThread;
    private volatile ServerBossEvent bossBar;

    public BatchPregen(
        ServerLevel level,
        ChunkBatchPlan plan,
        PregenSaveFile saveFile,
        int sizeBlocks,
        int centerX,
        int centerZ,
        int batchSizeBlocks,
        int threads,
        PregenConfig.Depth depth,
        boolean skipExisting,
        boolean releaseEachBatch
    ) {
        this.level = level;
        this.plan = plan;
        this.saveFile = saveFile;
        this.sizeBlocks = sizeBlocks;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.batchSizeBlocks = batchSizeBlocks;
        this.threads = threads;
        this.depth = depth;
        this.skipExisting = skipExisting;
        this.releaseEachBatch = releaseEachBatch;
    }

    public void start() {
        MinecraftServer server = level.getServer();
        this.bossBar = new ServerBossEvent(
            UUID.randomUUID(),
            Component.translatable("argon.pregen.bossbar", 0, plan.totalChunks(), "0.0"),
            BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.PROGRESS
        );
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            this.bossBar.addPlayer(player);
        }
        Thread t = new Thread(this::runLoop, "argon-pregen-runner");
        t.setDaemon(true);
        this.runnerThread = t;
        t.start();
    }

    public void requestStop() {
        cancelled.set(true);
        if (state == State.RUNNING) {
            state = State.STOPPING;
        }
        saveFile.setLastStopped(true);
    }

    public boolean isRunning() {
        return state == State.RUNNING || state == State.STOPPING;
    }

    public State state() {
        return state;
    }

    public int currentBatchIndex() {
        return currentBatchIdx.get();
    }

    public int completedBatches() {
        return completedBatches.get();
    }

    public int totalBatches() {
        return plan.totalBatches();
    }

    public int completedChunks() {
        return completedChunks.get();
    }

    public int skippedChunks() {
        return skippedChunks.get();
    }

    public int totalChunks() {
        return plan.totalChunks();
    }

    public int currentMinX() {
        return currentMinX.get();
    }

    public int currentMinZ() {
        return currentMinZ.get();
    }

    public int centerX() {
        return centerX;
    }

    public int centerZ() {
        return centerZ;
    }

    public String worldName() {
        return level.dimension().identifier().toString();
    }

    public double progressPercent() {
        int total = plan.totalChunks();
        if (total <= 0) {
            return 100.0D;
        }
        return Math.min(100.0D, (completedChunks.get() * 100.0D) / total);
    }

    public long elapsedMillis() {
        return Math.max(0L, System.currentTimeMillis() - startedMs);
    }

    public double chunksPerSecond() {
        double recent = this.recentCps;
        if (recent > 0.0D) {
            return recent;
        }
        double secs = elapsedMillis() / 1000.0D;
        return secs <= 0.1D ? 0.0D : (completedChunks.get() - skippedChunks.get()) / secs;
    }

    public String eta() {
        double rate = chunksPerSecond();
        int remaining = Math.max(0, plan.totalChunks() - completedChunks.get());
        if (rate <= 0.05D || remaining == 0) {
            return "--";
        }
        return formatDuration((long) ((remaining / rate) * 1000.0D));
    }

    public static String formatDuration(long ms) {
        long secs = Math.max(0L, ms / 1000L);
        long h = secs / 3600L;
        long m = (secs % 3600L) / 60L;
        long s = secs % 60L;
        if (h > 0L) {
            return String.format(Locale.ROOT, "%dh %02dm %02ds", h, m, s);
        }
        if (m > 0L) {
            return String.format(Locale.ROOT, "%dm %02ds", m, s);
        }
        return String.format(Locale.ROOT, "%ds", s);
    }

    private ChunkStatus targetStatus() {
        return switch (depth) {
            //? if >=26.3 {
            case TERRAIN -> ChunkStatus.TERRAIN;
            //?} else {
            /*case TERRAIN -> ChunkStatus.CARVERS;
            *///?}
            case FEATURES -> ChunkStatus.FEATURES;
            case FULL -> ChunkStatus.FULL;
        };
    }

    private void runLoop() {
        recentWindowStartNs.set(System.nanoTime());
        saveFile.setLastRun(sizeBlocks, centerX, centerZ, plan.shape(), false);
        saveFile.setLastStopped(false);

        int poolThreads = Math.max(1, threads);
        PriorityWorkerPool pool = new PriorityWorkerPool(poolThreads, r -> {
            Thread t = new Thread(r, "argon-pregen-worker");
            t.setDaemon(true);
            t.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
            return t;
        });
        ExecutorService saveExec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "argon-pregen-save");
            t.setDaemon(true);
            return t;
        });

        MinecraftServer server = level.getServer();
        ServerChunkCache chunkSource = level.getChunkSource();
        ChunkStatus status = targetStatus();
        int tilesPerAxis = plan.tilesPerAxis();
        int batchNum = 0;

        try {
            if (!skipExisting) {
                saveFile.forget(plan);
            }
            for (int tz = 0; tz < tilesPerAxis && !cancelled.get(); tz++) {
                for (int tx = 0; tx < tilesPerAxis && !cancelled.get(); tx++) {
                    ChunkBatchPlan.Tile tile = plan.tile(tx, tz);
                    if (!plan.isBatch(tile)) {
                        continue;
                    }
                    batchNum++;
                    currentBatchIdx.set(batchNum);
                    currentMinX.set(tile.minBlockX());
                    currentMinZ.set(tile.minBlockZ());

                    List<ChunkPos> toGen = new ArrayList<>();
                    List<ChunkPos> doneInTile = new ArrayList<>();
                    int maxX = tile.minChunkX() + tile.chunksX();
                    int maxZ = tile.minChunkZ() + tile.chunksZ();
                    for (int cz = tile.minChunkZ(); cz < maxZ; cz++) {
                        for (int cx = tile.minChunkX(); cx < maxX; cx++) {
                            if (!plan.generates(cx, cz)) {
                                continue;
                            }
                            if (skipExisting && saveFile.isDone(cx, cz)) {
                                if (plan.containsChunk(cx, cz)) {
                                    skippedChunks.incrementAndGet();
                                    completedChunks.incrementAndGet();
                                }
                                continue;
                            }
                            toGen.add(new ChunkPos(cx, cz));
                        }
                    }

                    if (toGen.isEmpty()) {
                        completedBatches.incrementAndGet();
                        updateBossBar(server);
                        continue;
                    }

                    int groupSize = Math.max(8, Math.min(64, poolThreads * 4));
                    for (int i = 0; i < toGen.size() && !cancelled.get(); i += groupSize) {
                        int end = Math.min(toGen.size(), i + groupSize);
                        List<CompletableFuture<?>> futures = new ArrayList<>(end - i);
                        for (int j = i; j < end; j++) {
                            ChunkPos cp = toGen.get(j);
                            if (PregenConfig.parallelSteps) {
                                futures.add(CompletableFuture.supplyAsync(() -> {
                                    chunkSource.getChunk(cp.x(), cp.z(), status, true);
                                    return null;
                                }, ChunkEngine.get().workerPool().executor()));
                            } else {
                                CompletableFuture<Void> fut = new CompletableFuture<>();
                                server.execute(() -> {
                                    try {
                                        chunkSource.getChunk(cp.x(), cp.z(), status, true);
                                        fut.complete(null);
                                    } catch (Throwable t) {
                                        fut.completeExceptionally(t);
                                    }
                                });
                                futures.add(fut);
                            }
                        }
                        for (CompletableFuture<?> f : futures) {
                            try {
                                f.join();
                            } catch (Throwable t) {
                                ArgonLog.warn("pregen chunk failed ({})", t.getMessage());
                            }
                        }
                        for (int j = i; j < end; j++) {
                            ChunkPos cp = toGen.get(j);
                            doneInTile.add(cp);
                            if (plan.containsChunk(cp.x(), cp.z())) {
                                int done = completedChunks.incrementAndGet();
                                recordRate(1);
                                if ((done & 31) == 0) {
                                    updateBossBar(server);
                                }
                            }
                        }
                    }

                    if (!doneInTile.isEmpty()) {
                        if (depth == PregenConfig.Depth.FULL) {
                            saveFile.markDone(doneInTile);
                        } else {
                            saveFile.markEarly(doneInTile);
                        }
                        saveFile.clearAutoResumes();
                        try {
                            saveFile.save();
                        } catch (IOException e) {
                            ArgonLog.warn("failed saving pregen state ({})", e.getMessage());
                        }
                    }
                    completedBatches.incrementAndGet();
                    updateBossBar(server);

                    if (releaseEachBatch && !cancelled.get()) {
                        System.gc();
                    }
                }
            }

            boolean finished = !cancelled.get();
            saveFile.setLastRun(sizeBlocks, centerX, centerZ, plan.shape(), finished);
            saveFile.setLastStopped(!finished);
            try {
                saveFile.save();
            } catch (IOException e) {
                ArgonLog.warn("failed saving final pregen state ({})", e.getMessage());
            }
            state = finished ? State.COMPLETED : State.STOPPED;
            broadcast(server, finished
                ? Component.translatable("argon.pregen.done", completedChunks.get(), formatDuration(elapsedMillis()))
                : Component.translatable("argon.pregen.stopped", completedChunks.get(), plan.totalChunks()));
        } catch (Throwable t) {
            state = State.FAILED;
            ArgonLog.error("pregen failed ({})", t.toString());
            broadcast(server, Component.translatable("argon.pregen.failed", t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
        } finally {
            pool.shutdownNow();
            saveExec.shutdownNow();
            try {
                pool.awaitTermination(5L, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            ServerBossEvent bar = this.bossBar;
            if (bar != null) {
                server.execute(bar::removeAllPlayers);
            }
            PregenRuns.onFinished(this);
        }
    }

    private void recordRate(int delta) {
        int count = recentWindowChunks.addAndGet(delta);
        long now = System.nanoTime();
        long start = recentWindowStartNs.get();
        long elapsed = now - start;
        if (elapsed >= 1_000_000_000L && recentWindowStartNs.compareAndSet(start, now)) {
            recentWindowChunks.addAndGet(-count);
            this.recentCps = count / (elapsed / 1_000_000_000.0D);
        }
    }

    private void updateBossBar(MinecraftServer server) {
        ServerBossEvent bar = this.bossBar;
        if (bar == null) {
            return;
        }
        float pct = (float) (progressPercent() / 100.0D);
        String rate = String.format(Locale.ROOT, "%.1f", chunksPerSecond());
        int done = completedChunks.get();
        int total = plan.totalChunks();
        server.execute(() -> {
            bar.setProgress(Math.clamp(pct, 0.0F, 1.0F));
            bar.setName(Component.translatable("argon.pregen.bossbar", done, total, rate));
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                bar.addPlayer(player);
            }
        });
    }

    private static void broadcast(MinecraftServer server, Component msg) {
        server.execute(() -> server.getPlayerList().broadcastSystemMessage(msg, false));
    }
}
