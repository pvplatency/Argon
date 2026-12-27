package dev.qborder.argon.mixin.pack;

import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.startup.StartupTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.4 {
import net.minecraft.client.DeltaTracker;
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.packs.resources.ReloadInstance;
*///?}

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    //? if >=26.4 {
    @Shadow
    private long fadeOutStart;

    @Shadow
    private float fadeOutAnim() {
        throw new AssertionError();
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void argon$skipFadeOut(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (this.fadeOutStart > -1L && PackConfig.isSkipLoadingFadeActive()) {
            StartupTimer.recordMenuReady();
            this.minecraft.gui.setOverlay(null);
        }
    }
    //?} else {
    /*@WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;isReadyToFadeOut()Z"
        )
    )
    private boolean argon$skipFadeOut(LoadingOverlay instance, Operation<Boolean> original) {
        if (PackConfig.isSkipLoadingFadeActive()) {
            StartupTimer.recordMenuReady();
            this.minecraft.gui.setOverlay(null);
            return true;
        }
        return original.call(instance);
    }
    *///?}
}
