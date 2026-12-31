package dev.qborder.argon.mixin.cull;

import dev.qborder.argon.cull.EntityCuller;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherCullMixin {
    @Inject(method = "prepare", at = @At("HEAD"))
    private void argonCull$prepare(Camera camera, Entity crosshairPickEntity, CallbackInfo ci) {
        EntityCuller.beginFrame();
    }

    //? if >=26.3 {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void argonCull$shouldRender(
        E entity,
        Frustum culler,
        double camX,
        double camY,
        double camZ,
        float partialTicks,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (EntityCuller.shouldCull(entity, camX, camY, camZ)) {
            cir.setReturnValue(false);
        }
    }
    //?} else {
    /*@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void argonCull$shouldRender(
        E entity,
        Frustum culler,
        double camX,
        double camY,
        double camZ,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (EntityCuller.shouldCull(entity, camX, camY, camZ)) {
            cir.setReturnValue(false);
        }
    }
    *///?}
}
