package dev.qborder.argon.mixin.entity;

import dev.qborder.argon.entity.EntityRenderConfig;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> extends EntityRenderer<T, S> {
    protected LivingEntityRendererMixin() {
        super(null);
    }

    @Inject(method = "extractNameTags", at = @At("HEAD"), cancellable = true)
    private void argon$skipUnusedNameTagAttributes(T entity, S state, float partialTicks, CallbackInfo ci) {
        if (!EntityRenderConfig.isActive()) {
            return;
        }
        if (this.entityRenderDispatcher.camera == null) {
            ci.cancel();
            return;
        }
        state.distanceToCameraSq = this.entityRenderDispatcher.distanceToSqr(entity);
        if (!this.shouldShowName(entity, state.distanceToCameraSq)) {
            ci.cancel();
        }
    }
}
