package dev.qborder.argon.mixin.blockentity.compat.vanillin;

import com.zurrtum.create.client.vanillin.VanillaVisuals;
import dev.qborder.argon.blockentity.compat.ModCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = VanillaVisuals.class, remap = false)
public class VanillinVisualsMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void argonBe$onVanillaVisualsInit(CallbackInfo ci) {
        ModCompat.preventConflictsWithVanillin();
    }

    @Inject(method = "onReloadModel", at = @At("TAIL"))
    private static void argonBe$onVanillaVisualsReload(CallbackInfo ci) {
        ModCompat.preventConflictsWithVanillin();
    }
}