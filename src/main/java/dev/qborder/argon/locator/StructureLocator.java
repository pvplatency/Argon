package dev.qborder.argon.locator;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.datafixers.util.Pair;
import dev.qborder.argon.ArgonClient;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;

public final class StructureLocator {
    private static final AtomicInteger WORKER_INDEX = new AtomicInteger(1);
    private static final ConcurrentHashMap<SearchKey, PendingLocate<?>> ACTIVE_SEARCHES = new ConcurrentHashMap<>();
    private static final Cache<SearchKey, Optional<Object>> RESULT_CACHE = CacheBuilder.newBuilder()
        .expireAfterWrite(Duration.ofSeconds(15))
        .maximumSize(256)
        .build();

    private static ExecutorService executor;
    private static LocateLimiter limiter;
    private static boolean stopped;

    private record SearchKey(
        MinecraftServer server,
        ResourceKey<Level> dimension,
        Object target,
        int cellX,
        int cellZ,
        int radius
    ) {
        static SearchKey of(ServerLevel level, Object target, BlockPos origin, int radius) {
            return new SearchKey(
                level.getServer(),
                level.dimension(),
                target,
                Math.floorDiv(origin.getX(), 64),
                Math.floorDiv(origin.getZ(), 64),
                radius
            );
        }
    }

    private StructureLocator() {
    }

    public static void start() {
        synchronized (StructureLocator.class) {
            stop();
            stopped = false;
            int active = LocatorConfig.maxActive;
            int queued = LocatorConfig.maxQueued;
            limiter = new LocateLimiter(active, queued);
            executor = Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual()
                    .name("argon-locator-", WORKER_INDEX.getAndIncrement())
                    .uncaughtExceptionHandler((thread, error) ->
                        ArgonClient.LOG.error("[Argon] locator worker failed: {}", thread.getName(), error))
                    .factory()
            );
            ArgonClient.LOG.info("[Argon] locator ready (active={}, queued={})", active, queued);
        }
    }

    public static void stop() {
        ExecutorService oldExecutor;
        List<PendingLocate<?>> pending;
        synchronized (StructureLocator.class) {
            oldExecutor = executor;
            executor = null;
            limiter = null;
            stopped = true;
            pending = List.copyOf(ACTIVE_SEARCHES.values());
            ACTIVE_SEARCHES.clear();
            RESULT_CACHE.invalidateAll();
        }

        for (PendingLocate<?> item : pending) {
            item.shutdown();
        }

        if (oldExecutor == null) {
            return;
        }
        oldExecutor.shutdown();
        try {
            if (!oldExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                List<Runnable> leftover = oldExecutor.shutdownNow();
                ArgonClient.LOG.warn("[Argon] locator shutdown timed out, dropped={}", leftover.size());
            }
        } catch (InterruptedException e) {
            oldExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public static void applyLimits() {
        synchronized (StructureLocator.class) {
            if (limiter != null) {
                limiter.update(LocatorConfig.maxActive, LocatorConfig.maxQueued);
            }
        }
    }

    public static boolean isLevelActive(ServerLevel level) {
        MinecraftServer server = level.getServer();
        return !server.isStopped() && server.getLevel(level.dimension()) == level;
    }

    private static Future<?> submit(CompletableFuture<?> future, Runnable task) {
        synchronized (StructureLocator.class) {
            if (executor == null || executor.isShutdown()) {
                if (stopped) {
                    future.completeExceptionally(new RejectedExecutionException("locator stopped"));
                    return CompletableFuture.completedFuture(null);
                }
                start();
            }
            LocateLimiter currentLimiter = limiter;
            if (currentLimiter == null) {
                future.completeExceptionally(new RejectedExecutionException("locator limiter missing"));
                return CompletableFuture.completedFuture(null);
            }
            if (!currentLimiter.tryAdmit()) {
                future.completeExceptionally(new RejectedExecutionException(
                    "locator busy (max active=" + LocatorConfig.maxActive + ", queued=" + LocatorConfig.maxQueued + ")"
                ));
                return CompletableFuture.completedFuture(null);
            }
            FutureTask<Void> wrapped = currentLimiter.wrap(future, task);
            try {
                executor.execute(wrapped);
                return wrapped;
            } catch (RejectedExecutionException e) {
                wrapped.cancel(false);
                future.completeExceptionally(e);
                return CompletableFuture.completedFuture(null);
            }
        }
    }

    public static SearchHandle<BlockPos> locate(
        ServerLevel level,
        TagKey<Structure> tag,
        BlockPos origin,
        int radius,
        boolean skipKnown
    ) {
        if (!skipKnown) {
            SearchKey key = SearchKey.of(level, tag, origin, radius);
            return shared(level, key, () -> startLevelSearch(level, key, tag, origin, radius, false));
        }
        return startLevelSearch(level, null, tag, origin, radius, true);
    }

    public static SearchHandle<BlockPos> locate(
        ServerLevel level,
        HolderSet<Structure> structures,
        BlockPos origin,
        int radius,
        boolean skipKnown
    ) {
        if (!skipKnown) {
            SearchKey key = SearchKey.of(level, structures, origin, radius);
            return shared(level, key, () -> startLevelSetSearch(level, key, structures, origin, radius, false));
        }
        return startLevelSetSearch(level, null, structures, origin, radius, true);
    }

    public static SearchHandle<Pair<BlockPos, Holder<Structure>>> locatePair(
        ServerLevel level,
        HolderSet<Structure> structures,
        BlockPos origin,
        int radius,
        boolean skipKnown
    ) {
        if (!skipKnown) {
            SearchKey key = SearchKey.of(level, new PairKey(structures), origin, radius);
            return shared(level, key, () -> startGeneratorSearch(level, key, structures, origin, radius, false));
        }
        return startGeneratorSearch(level, null, structures, origin, radius, true);
    }

    public static SearchHandle<Pair<BlockPos, Holder<Biome>>> locateBiome(
        ServerLevel level,
        ResourceOrTagArgument.Result<Biome> biome,
        BlockPos origin,
        int radius,
        int stepHorizontal,
        int stepVertical
    ) {
        SearchKey key = SearchKey.of(level, biome.asPrintable(), origin, radius);
        return shared(level, key, () -> startBiomeSearch(level, key, biome, origin, radius, stepHorizontal, stepVertical));
    }

    private record PairKey(HolderSet<Structure> structures) {
    }

    @SuppressWarnings("unchecked")
    private static <T> SearchHandle<T> shared(ServerLevel level, SearchKey key, Supplier<SearchHandle<T>> starter) {
        Optional<Object> cached = RESULT_CACHE.getIfPresent(key);
        if (cached != null) {
            CompletableFuture<T> done = CompletableFuture.completedFuture((T) cached.orElse(null));
            return new SearchHandle<>(level.getServer(), done, done);
        }

        while (true) {
            PendingLocate<T> candidate = new PendingLocate<>(item -> ACTIVE_SEARCHES.remove(key, item));
            PendingLocate<T> existing = (PendingLocate<T>) ACTIVE_SEARCHES.putIfAbsent(key, candidate);
            boolean owner = existing == null;
            PendingLocate<T> active = owner ? candidate : existing;

            CompletableFuture<T> child = active.subscribe();
            if (child == null) {
                ACTIVE_SEARCHES.remove(key, active);
                continue;
            }
            SearchHandle<T> handle = new SearchHandle<>(level.getServer(), child, child);
            if (!owner) {
                return handle;
            }
            try {
                active.attach(starter.get());
            } catch (Throwable error) {
                active.fail(error);
            }
            return handle;
        }
    }

    private static SearchHandle<BlockPos> startLevelSearch(
        ServerLevel level,
        SearchKey cacheKey,
        TagKey<Structure> tag,
        BlockPos origin,
        int radius,
        boolean skipKnown
    ) {
        CompletableFuture<BlockPos> future = new CompletableFuture<>();
        Future<?> task = submit(future, () -> {
            try {
                long t0 = System.nanoTime();
                BlockPos pos = level.findNearestMapStructure(tag, origin, radius, skipKnown);
                if (cacheKey != null) {
                    RESULT_CACHE.put(cacheKey, Optional.ofNullable(pos));
                }
                long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
                if (pos == null) {
                    ArgonClient.LOG.debug("[Argon] no {} found ({}ms)", tag.location(), ms);
                } else {
                    ArgonClient.LOG.debug("[Argon] found {} at {} ({}ms)", tag.location(), pos, ms);
                }
                future.complete(pos);
            } catch (Throwable error) {
                ArgonClient.LOG.error("[Argon] locate failed for {}", tag.location(), error);
                future.completeExceptionally(error);
            }
        });
        return new SearchHandle<>(level.getServer(), future, task);
    }

    private static SearchHandle<BlockPos> startLevelSetSearch(
        ServerLevel level,
        SearchKey cacheKey,
        HolderSet<Structure> structures,
        BlockPos origin,
        int radius,
        boolean skipKnown
    ) {
        CompletableFuture<BlockPos> future = new CompletableFuture<>();
        Future<?> task = submit(future, () -> {
            try {
                long t0 = System.nanoTime();
                //? if >=26.3 {
                BlockPos pos = level.findNearestMapStructure(structures, origin, radius, skipKnown);
                //?} else {
                /*Pair<BlockPos, Holder<Structure>> pair = level.getChunkSource()
                    .getGenerator()
                    .findNearestMapStructure(level, structures, origin, radius, skipKnown);
                BlockPos pos = pair != null ? pair.getFirst() : null;
                *///?}
                if (cacheKey != null) {
                    RESULT_CACHE.put(cacheKey, Optional.ofNullable(pos));
                }
                long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
                if (pos == null) {
                    ArgonClient.LOG.debug("[Argon] no structure found ({}ms)", ms);
                } else {
                    ArgonClient.LOG.debug("[Argon] found structure at {} ({}ms)", pos, ms);
                }
                future.complete(pos);
            } catch (Throwable error) {
                ArgonClient.LOG.error("[Argon] locate failed for {}", structures, error);
                future.completeExceptionally(error);
            }
        });
        return new SearchHandle<>(level.getServer(), future, task);
    }

    private static SearchHandle<Pair<BlockPos, Holder<Structure>>> startGeneratorSearch(
        ServerLevel level,
        SearchKey cacheKey,
        HolderSet<Structure> structures,
        BlockPos origin,
        int radius,
        boolean skipKnown
    ) {
        CompletableFuture<Pair<BlockPos, Holder<Structure>>> future = new CompletableFuture<>();
        Future<?> task = submit(future, () -> {
            try {
                long t0 = System.nanoTime();
                Pair<BlockPos, Holder<Structure>> found = level.getChunkSource()
                    .getGenerator()
                    .findNearestMapStructure(level, structures, origin, radius, skipKnown);
                if (cacheKey != null) {
                    RESULT_CACHE.put(cacheKey, Optional.ofNullable(found));
                }
                long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
                if (found == null) {
                    ArgonClient.LOG.debug("[Argon] no structure match ({}ms)", ms);
                } else {
                    ArgonClient.LOG.debug("[Argon] found structure at {} ({}ms)", found.getFirst(), ms);
                }
                future.complete(found);
            } catch (Throwable error) {
                ArgonClient.LOG.error("[Argon] structure locate failed", error);
                future.completeExceptionally(error);
            }
        });
        return new SearchHandle<>(level.getServer(), future, task);
    }

    private static SearchHandle<Pair<BlockPos, Holder<Biome>>> startBiomeSearch(
        ServerLevel level,
        SearchKey cacheKey,
        ResourceOrTagArgument.Result<Biome> biome,
        BlockPos origin,
        int radius,
        int stepHorizontal,
        int stepVertical
    ) {
        CompletableFuture<Pair<BlockPos, Holder<Biome>>> future = new CompletableFuture<>();
        Future<?> task = submit(future, () -> {
            try {
                long t0 = System.nanoTime();
                Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(
                    biome, origin, radius, stepHorizontal, stepVertical
                );
                RESULT_CACHE.put(cacheKey, Optional.ofNullable(found));
                long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
                if (found == null) {
                    ArgonClient.LOG.debug("[Argon] no biome {} found ({}ms)", biome.asPrintable(), ms);
                } else {
                    ArgonClient.LOG.debug("[Argon] found biome {} at {} ({}ms)", biome.asPrintable(), found.getFirst(), ms);
                }
                future.complete(found);
            } catch (Throwable error) {
                ArgonClient.LOG.error("[Argon] biome locate failed for {}", biome.asPrintable(), error);
                future.completeExceptionally(error);
            }
        });
        return new SearchHandle<>(level.getServer(), future, task);
    }

    public record SearchHandle<T>(MinecraftServer server, CompletableFuture<T> future, Future<?> taskFuture) {
        public SearchHandle<T> handleOnServer(BiConsumer<T, Throwable> handler) {
            future.handle((value, error) -> {
                server.schedule(new TickTask(server.getTickCount(), () -> handler.accept(value, error)));
                return null;
            });
            return this;
        }

        public SearchHandle<T> withTimeout(long timeout, TimeUnit unit) {
            future.orTimeout(timeout, unit);
            return this;
        }

        public void cancel() {
            taskFuture.cancel(true);
            future.cancel(false);
        }
    }
}
