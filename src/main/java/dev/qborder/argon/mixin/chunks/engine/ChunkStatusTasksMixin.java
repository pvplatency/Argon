package dev.qborder.argon.mixin.chunks.engine;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.engine.ChunkEngine;
import dev.qborder.argon.chunks.engine.LoadPacer;
import dev.qborder.argon.chunks.engine.StageTimer;
import dev.qborder.argon.chunks.engine.TaskQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkStatusTasks.class)
public abstract class ChunkStatusTasksMixin {
    @Unique
    private static final ThreadLocal<Boolean> ARGON$IN_WORKER = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Unique
    private static CompletableFuture<ChunkAccess> argon$dispatch(
        ChunkPos pos,
        int statusRank,
        StageTimer.Stage stage,
        Supplier<CompletableFuture<ChunkAccess>> taskCall
    ) {
        StageTimer timer = ChunkEngine.get().stageTimer();
        timer.enterWorldgenTask();
        Executor pool = ChunkEngine.get().workerPool().executor();
        boolean measure = stage != null && (ChunkLoadConfig.isClientEnv() || StageTimer.profilingEnabled);
        try {
            return TaskQueue.submitFuture(pos.x(), pos.z(), statusRank, () -> {
                long t0 = measure ? System.nanoTime() : 0L;
                ARGON$IN_WORKER.set(Boolean.TRUE);
                CompletableFuture<ChunkAccess> inner;
                try {
                    inner = taskCall.get();
                } catch (Throwable t) {
                    ARGON$IN_WORKER.set(Boolean.FALSE);
                    if (measure) {
                        timer.record(stage, System.nanoTime() - t0);
                    }
                    timer.exitWorldgenTask();
                    ArgonLog.error("chunk stage {} failed at {} ({})", stage, pos, t.toString());
                    throw t;
                }
                ARGON$IN_WORKER.set(Boolean.FALSE);
                if (inner == null) {
                    if (measure) {
                        timer.record(stage, System.nanoTime() - t0);
                    }
                    timer.exitWorldgenTask();
                    return CompletableFuture.completedFuture(null);
                }
                if (inner.isDone()) {
                    try {
                        inner.join();
                        return inner;
                    } catch (Throwable t) {
                        ArgonLog.error("chunk stage {} failed at {} ({})", stage, pos, t.toString());
                        throw t;
                    } finally {
                        if (measure) {
                            timer.record(stage, System.nanoTime() - t0);
                        }
                        timer.exitWorldgenTask();
                    }
                }
                return inner.whenComplete((res, err) -> {
                    if (err != null) {
                        ArgonLog.error("chunk stage {} failed at {} ({})", stage, pos, err.toString());
                    }
                    if (measure) {
                        timer.record(stage, System.nanoTime() - t0);
                    }
                    timer.exitWorldgenTask();
                });
            }, pool);
        } catch (Throwable t) {
            timer.exitWorldgenTask();
            throw t;
        }
    }

    @Unique
    private static boolean argon$shouldParallelize() {
        return ChunkLoadConfig.engineActive() && ChunkLoadConfig.parallelStatusTasks && !ARGON$IN_WORKER.get();
    }

    @Inject(method = "generateStructureStarts", at = @At("HEAD"), cancellable = true)
    private static void argon$structureStarts(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 1, StageTimer.Stage.STRUCTURE_STARTS,
            () -> ChunkStatusTasks.generateStructureStarts(context, step, cache, chunk)));
    }

    @Inject(method = "generateStructureReferences", at = @At("HEAD"), cancellable = true)
    private static void argon$structureRefs(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 2, null,
            () -> ChunkStatusTasks.generateStructureReferences(context, step, cache, chunk)));
    }

    //? if >=26.4 {
    @Inject(method = "generateNoiseBiomes", at = @At("HEAD"), cancellable = true)
    private static void argon$noiseBiomes(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 3, StageTimer.Stage.BIOMES,
            () -> ChunkStatusTasks.generateNoiseBiomes(context, step, cache, chunk)));
    }

    @Inject(method = "upscaleBiomes", at = @At("HEAD"), cancellable = true)
    private static void argon$upscaleBiomes(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 4, StageTimer.Stage.BIOMES,
            () -> ChunkStatusTasks.upscaleBiomes(context, step, cache, chunk)));
    }

    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private static void argon$buildTerrain(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 5, StageTimer.Stage.NOISE,
            () -> ChunkStatusTasks.buildTerrain(context, step, cache, chunk)));
    }
    //?} elif >=26.3 {
    /*@Inject(method = "generateBiomes", at = @At("HEAD"), cancellable = true)
    private static void argon$biomes(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 3, StageTimer.Stage.BIOMES,
            () -> ChunkStatusTasks.generateBiomes(context, step, cache, chunk)));
    }

    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private static void argon$buildTerrain(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 4, StageTimer.Stage.NOISE,
            () -> ChunkStatusTasks.buildTerrain(context, step, cache, chunk)));
    }
    *///?} else {
    /*@Inject(method = "generateBiomes", at = @At("HEAD"), cancellable = true)
    private static void argon$biomes(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 3, StageTimer.Stage.BIOMES,
            () -> ChunkStatusTasks.generateBiomes(context, step, cache, chunk)));
    }

    @Inject(method = "generateNoise", at = @At("HEAD"), cancellable = true)
    private static void argon$noise(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 4, StageTimer.Stage.NOISE,
            () -> ChunkStatusTasks.generateNoise(context, step, cache, chunk)));
    }

    @Inject(method = "generateSurface", at = @At("HEAD"), cancellable = true)
    private static void argon$surface(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 5, StageTimer.Stage.SURFACE,
            () -> ChunkStatusTasks.generateSurface(context, step, cache, chunk)));
    }

    @Inject(method = "generateCarvers", at = @At("HEAD"), cancellable = true)
    private static void argon$carvers(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 6, StageTimer.Stage.CARVERS,
            () -> ChunkStatusTasks.generateCarvers(context, step, cache, chunk)));
    }
    *///?}

    @Inject(method = "generateFeatures", at = @At("HEAD"), cancellable = true)
    private static void argon$features(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        StageTimer timer = ChunkEngine.get().stageTimer();
        timer.enterWorldgenTask();
        ChunkPos pos = chunk.getPos();
        Executor pool = ChunkEngine.get().workerPool().executor();
        boolean measure = ChunkLoadConfig.isClientEnv() || StageTimer.profilingEnabled;
        try {
            CompletableFuture<ChunkAccess> fut = ChunkEngine.get().areaLock().runAsyncFuture(
                pos.x(), pos.z(), Math.max(1, step.blockStateWriteRadius()), () -> {
                    long t0 = measure ? System.nanoTime() : 0L;
                    ARGON$IN_WORKER.set(Boolean.TRUE);
                    CompletableFuture<ChunkAccess> inner;
                    try {
                        inner = ChunkStatusTasks.generateFeatures(context, step, cache, chunk);
                    } catch (Throwable t) {
                        ARGON$IN_WORKER.set(Boolean.FALSE);
                        if (measure) {
                            timer.record(StageTimer.Stage.FEATURES, System.nanoTime() - t0);
                        }
                        timer.exitWorldgenTask();
                        ArgonLog.error("chunk features failed at {} ({})", pos, t.toString());
                        throw t;
                    }
                    ARGON$IN_WORKER.set(Boolean.FALSE);
                    if (inner == null) {
                        if (measure) {
                            timer.record(StageTimer.Stage.FEATURES, System.nanoTime() - t0);
                        }
                        timer.exitWorldgenTask();
                        return CompletableFuture.completedFuture(null);
                    }
                    if (inner.isDone()) {
                        try {
                            inner.join();
                            return inner;
                        } catch (Throwable t) {
                            ArgonLog.error("chunk features failed at {} ({})", pos, t.toString());
                            throw t;
                        } finally {
                            if (measure) {
                                timer.record(StageTimer.Stage.FEATURES, System.nanoTime() - t0);
                            }
                            timer.exitWorldgenTask();
                        }
                    }
                    return inner.whenComplete((res, err) -> {
                        if (err != null) {
                            ArgonLog.error("chunk features failed at {} ({})", pos, err.toString());
                        }
                        if (measure) {
                            timer.record(StageTimer.Stage.FEATURES, System.nanoTime() - t0);
                        }
                        timer.exitWorldgenTask();
                    });
                }, pool);
            cir.setReturnValue(fut);
        } catch (Throwable t) {
            timer.exitWorldgenTask();
            throw t;
        }
    }

    @Inject(method = "generateSpawn", at = @At("HEAD"), cancellable = true)
    private static void argon$spawn(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (!argon$shouldParallelize()) {
            return;
        }
        cir.setReturnValue(argon$dispatch(chunk.getPos(), 8, null, () -> {
            try {
                return ChunkStatusTasks.generateSpawn(context, step, cache, chunk);
            } catch (Throwable t) {
                ArgonLog.devWarn("spawn stage failed on worker at {}, retrying main ({})", chunk.getPos(), t.toString());
                return CompletableFuture.supplyAsync(() -> {
                    ARGON$IN_WORKER.set(Boolean.TRUE);
                    try {
                        return ChunkStatusTasks.generateSpawn(context, step, cache, chunk);
                    } finally {
                        ARGON$IN_WORKER.set(Boolean.FALSE);
                    }
                }, context.mainThreadExecutor()).thenCompose(f -> f);
            }
        }));
    }

    @WrapMethod(method = "initializeLight")
    private static CompletableFuture<ChunkAccess> argon$fenceInitLight(
        WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
        Operation<CompletableFuture<ChunkAccess>> original
    ) {
        if (!ChunkLoadConfig.engineActive() || !ChunkLoadConfig.parallelStatusTasks) {
            return original.call(context, step, cache, chunk);
        }
        ChunkPos pos = chunk.getPos();
        CompletableFuture<Void> fence = ChunkEngine.get().areaLock().whenCellFree(pos.x(), pos.z());
        if (fence.isDone()) {
            return original.call(context, step, cache, chunk);
        }
        return fence.thenCompose(ignored -> original.call(context, step, cache, chunk));
    }

    @WrapOperation(
        method = "full",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"
        )
    )
    private static CompletableFuture<ChunkAccess> argon$paceFull(
        Supplier<ChunkAccess> task,
        Executor mainExec,
        Operation<CompletableFuture<ChunkAccess>> original,
        @Local(argsOnly = true) WorldGenContext context,
        @Local(argsOnly = true) ChunkAccess chunk
    ) {
        if (!ChunkLoadConfig.engineActive() || !ChunkLoadConfig.adaptiveGovernor) {
            return original.call(task, mainExec);
        }
        ChunkPos pos = chunk.getPos();
        if (!LoadPacer.shouldPace(context.level(), pos.x(), pos.z())) {
            return original.call(task, mainExec);
        }
        return LoadPacer.enqueue(context.level(), pos.x(), pos.z(), task, mainExec);
    }
}
