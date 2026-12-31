package dev.qborder.argon.mixin.chunks.engine;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.engine.ChunkEngine;
import dev.qborder.argon.chunks.engine.FrameGuard;
import dev.qborder.argon.chunks.engine.LoadPacer;
import dev.qborder.argon.chunks.engine.MoveTracker;
import dev.qborder.argon.chunks.engine.TaskQueue;
import dev.qborder.argon.chunks.engine.TickBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerLevel.class)
public abstract class ServerLevelBudgetMixin {
    @Unique
    private int argon$tickCap = 256;

    @ModifyArg(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/ticks/LevelTicks;tick(JILjava/util/function/BiConsumer;)V",
            ordinal = 1
        ),
        index = 1,
        require = 0
    )
    private int argon$budgetLevelTicks(int vanillaMax) {
        if (!ChunkLoadConfig.engineActive() || !ChunkLoadConfig.adaptiveGovernor) {
            return vanillaMax;
        }
        FrameGuard gov = FrameGuard.get();
        double lastMs = TickBudget.lastRecordedTickMs();
        if (lastMs > 35.0D) {
            this.argon$tickCap = 96;
            return Math.min(vanillaMax, 96);
        }
        if (lastMs > 25.0D || gov.isServerTickPressured()) {
            this.argon$tickCap = 160;
            return Math.min(vanillaMax, 160);
        }
        MoveTracker.PlayerMotion[] motions = ChunkEngine.get().moveTracker().getAnyActiveMotions();
        for (MoveTracker.PlayerMotion m : motions) {
            if (m != null && m.speedXZ >= 0.65D) {
                this.argon$tickCap = 256;
                return Math.min(vanillaMax, 256);
            }
        }
        int activeWg = TaskQueue.inFlightCount() + ChunkEngine.get().areaLock().activeCount() + (LoadPacer.hasPending() ? 1 : 0);
        if (gov.isInitialWorldLoadWindow() || activeWg > 0 || lastMs > 16.0D) {
            this.argon$tickCap = 256;
            return Math.min(vanillaMax, 256);
        }
        int ramped = Math.clamp(this.argon$tickCap + 32, 256, 768);
        this.argon$tickCap = ramped;
        return Math.min(vanillaMax, ramped);
    }

    @WrapOperation(
        method = "getCurrentDifficultyAt",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"
        ),
        require = 0
    )
    private boolean argon$requireFullChunkForDifficulty(ServerLevel instance, BlockPos pos, Operation<Boolean> original) {
        if (!original.call(instance, pos)) {
            return false;
        }
        if (!ChunkLoadConfig.engineActive()) {
            return true;
        }
        return instance.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }
}
