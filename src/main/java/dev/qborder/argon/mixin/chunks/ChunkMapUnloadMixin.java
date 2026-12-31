package dev.qborder.argon.mixin.chunks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
public abstract class ChunkMapUnloadMixin {
    @ModifyExpressionValue(
        method = "processUnloads",
        at = @At(
            value = "INVOKE",
            remap = false,
            target = "Ljava/util/Queue;size()I"
        )
    )
    private int argon$captureUnloadCount(int queued, @Share("argonUnloads") LocalIntRef remaining) {
        remaining.set(queued);
        return queued;
    }

    @WrapOperation(
        method = "processUnloads",
        at = @At(
            value = "INVOKE",
            remap = false,
            target = "Ljava/util/function/BooleanSupplier;getAsBoolean()Z"
        )
    )
    private boolean argon$boundUnloads(
        BooleanSupplier haveTime,
        Operation<Boolean> original,
        @Share("argonUnloads") LocalIntRef remaining
    ) {
        if (!ChunkLoadConfig.enabled) {
            return original.call(haveTime);
        }
        int left = remaining.get();
        remaining.set(left - 1);
        return left > 0 && original.call(haveTime);
    }
}
