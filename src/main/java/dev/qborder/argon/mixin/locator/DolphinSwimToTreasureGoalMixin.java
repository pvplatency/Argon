package dev.qborder.argon.mixin.locator;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.ArgonClient;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.locator.StructureLocator;
import java.util.concurrent.CancellationException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.animal.dolphin.Dolphin$DolphinSwimToTreasureGoal", priority = 800)
public class DolphinSwimToTreasureGoalMixin {
    @Unique
    private StructureLocator.SearchHandle<BlockPos> argon$search;

    @Shadow
    @Final
    private Dolphin dolphin;

    @WrapOperation(
        method = "start",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;findNearestMapStructure(Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;"
        )
    )
    private BlockPos argon$locateTreasureAsync(
        ServerLevel level,
        TagKey<Structure> tag,
        BlockPos origin,
        int radius,
        boolean skipKnown,
        Operation<BlockPos> original
    ) {
        if (!LocatorConfig.isActive() || !LocatorConfig.dolphinTreasure) {
            return original.call(level, tag, origin, radius, skipKnown);
        }
        argon$search = StructureLocator.locate(level, StructureTags.DOLPHIN_LOCATED, origin, radius, skipKnown)
            .handleOnServer((pos, error) -> {
                if (error instanceof CancellationException) {
                    return;
                }
                if (error != null) {
                    ArgonClient.LOG.error("[Argon] dolphin treasure locate failed", error);
                    pos = null;
                }
                argon$applyResult(level, pos);
            });
        return null;
    }

    @Inject(method = "start", at = @At("RETURN"))
    private void argon$clearStuckOnStart(CallbackInfo ci) {
        if (argon$search != null) {
            ((DolphinGoalAccessor) this).argon$setStuck(false);
        }
    }

    @ModifyReturnValue(method = "canContinueToUse", at = @At("RETURN"))
    private boolean argon$keepGoalAlive(boolean original) {
        return original || (argon$search != null && dolphin.gotFish() && dolphin.getAirSupply() >= 100);
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void argon$cancelSearch(CallbackInfo ci) {
        if (argon$search != null) {
            argon$search.cancel();
            argon$search = null;
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void argon$waitForSearch(CallbackInfo ci) {
        if (argon$search != null) {
            ci.cancel();
        }
    }

    @Unique
    private void argon$applyResult(ServerLevel level, @Nullable BlockPos pos) {
        argon$search = null;
        if (!StructureLocator.isLevelActive(level) || dolphin.isRemoved() || !dolphin.isAlive() || dolphin.level() != level) {
            return;
        }
        if (pos != null) {
            ((DolphinAccessor) dolphin).argon$setTreasurePos(pos);
            ((DolphinGoalAccessor) this).argon$setStuck(false);
            level.broadcastEntityEvent(dolphin, (byte) 38);
        } else {
            ((DolphinGoalAccessor) this).argon$setStuck(true);
        }
    }
}
