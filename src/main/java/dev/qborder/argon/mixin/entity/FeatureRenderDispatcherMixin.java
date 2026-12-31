package dev.qborder.argon.mixin.entity;

import dev.qborder.argon.entity.EntityInstancedRenderer;
import dev.qborder.argon.entity.EntityLightCache;
import dev.qborder.argon.entity.EntityShadowCache;
import dev.qborder.argon.item.GenericItemBatcher;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FeatureRenderDispatcher.class)
public abstract class FeatureRenderDispatcherMixin {
    @Unique
    private Object argon$prevPrepareDispatcher;
    @Unique
    private Object argon$prevItemDispatcher;

    @Inject(method = "prepareFrameWithContext", at = @At("HEAD"))
    private void argon$enterPrepareFrame(
        FeatureFrameContext context,
        SubmitNodeStorage submitNodeStorage,
        CallbackInfoReturnable<FeatureRenderDispatcher.PreparedFrame> cir
    ) {
        this.argon$prevPrepareDispatcher = EntityInstancedRenderer.enterPrepare(this);
        this.argon$prevItemDispatcher = GenericItemBatcher.enterPrepare(this);
    }

    @Inject(
        method = "prepareFrameWithContext",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/StagedVertexBuffer;upload()V"
        )
    )
    private void argon$flushInstancedEntities(
        FeatureFrameContext context,
        SubmitNodeStorage submitNodeStorage,
        CallbackInfoReturnable<FeatureRenderDispatcher.PreparedFrame> cir
    ) {
        EntityInstancedRenderer.finishPrepare(this);
        GenericItemBatcher.finishPrepare(this);
        EntityShadowCache.beginFrame();
        EntityLightCache.beginFrame();
    }

    @Inject(method = "prepareFrameWithContext", at = @At("RETURN"))
    private void argon$exitPrepareFrame(
        FeatureFrameContext context,
        SubmitNodeStorage submitNodeStorage,
        CallbackInfoReturnable<FeatureRenderDispatcher.PreparedFrame> cir
    ) {
        EntityInstancedRenderer.exitPrepare(this.argon$prevPrepareDispatcher);
        GenericItemBatcher.exitPrepare(this.argon$prevItemDispatcher);
        this.argon$prevPrepareDispatcher = null;
        this.argon$prevItemDispatcher = null;
    }
}
