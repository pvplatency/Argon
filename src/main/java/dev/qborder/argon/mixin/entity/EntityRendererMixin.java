package dev.qborder.argon.mixin.entity;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.entity.EntityLightCache;
import dev.qborder.argon.entity.EntityRenderConfig;
import dev.qborder.argon.entity.EntityShadowCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
    @Shadow
    protected float getShadowRadius(S state) {
        return 0.0F;
    }

    @Shadow
    protected float getShadowStrength(S state) {
        return 1.0F;
    }

    @Inject(method = "getPackedLightCoords", at = @At("HEAD"), cancellable = true)
    private void argon$cachedPackedLightCoords(T entity, float partialTickTime, CallbackInfoReturnable<Integer> cir) {
        if (!EntityRenderConfig.isActive()) {
            return;
        }
        if (EntityLightCache.supportsFastLight((EntityRenderer<?, ?>) (Object) this)) {
            cir.setReturnValue(EntityLightCache.getPackedLightCoords(entity, partialTickTime, ArgonLog.isDevEnabled()));
        }
    }

    @Inject(method = "extractShadow", at = @At("HEAD"), cancellable = true)
    private void argon$cachedExtractShadow(S state, Minecraft minecraft, Level level, CallbackInfo ci) {
        if (!EntityRenderConfig.isActive()) {
            return;
        }
        EntityShadowCache.extractShadow(
            state,
            minecraft,
            level,
            this.getShadowRadius(state),
            this.getShadowStrength(state)
        );
        ci.cancel();
    }
}
