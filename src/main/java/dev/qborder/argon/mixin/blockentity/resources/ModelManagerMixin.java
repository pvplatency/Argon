package dev.qborder.argon.mixin.blockentity.resources;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qborder.argon.blockentity.compat.blacklist.Blacklist;
import dev.qborder.argon.blockentity.resources.ResourceUtil;

import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.resources.model.ModelManager;

@Mixin(ModelManager.class)
public abstract class ModelManagerMixin {

    @Inject(
        method = "apply",
        at = @At("TAIL")
    )
    private void argonBe$onTextureReloadComplete(CallbackInfo ci) {
        ResourceUtil.clearCache();
        Blacklist.load();
    }
}
