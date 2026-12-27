package dev.qborder.argon.mixin.locator;

import dev.qborder.argon.locator.EnderEyeTarget;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EyeOfEnder.class)
public class EyeOfEnderMixin implements EnderEyeTarget {
    @Unique
    private boolean argon$locating;

    @Override
    public void argon$setLocating(boolean locating) {
        this.argon$locating = locating;
    }

    @Inject(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V", shift = At.Shift.AFTER),
        cancellable = true
    )
    private void argon$pauseWhileLocating(CallbackInfo ci) {
        if (argon$locating) {
            ci.cancel();
        }
    }
}
