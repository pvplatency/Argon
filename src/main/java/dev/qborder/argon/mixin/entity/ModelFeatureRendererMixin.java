package dev.qborder.argon.mixin.entity;

import dev.qborder.argon.entity.EntityInstancedRenderer;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererMixin {
    @Shadow
    private <S> void prepareModel(ModelFeatureRenderer.Submit<S> submit) {
    }

    @Inject(method = "buildGroup", at = @At("HEAD"), cancellable = true)
    private void argon$batchBuildGroup(
        FeatureFrameContext context,
        List<ModelFeatureRenderer.Submit<?>> submits,
        CallbackInfo ci
    ) {
        List<ModelFeatureRenderer.Submit<?>> fallbacks = EntityInstancedRenderer.prepareGroup(this, submits);
        for (int i = 0; i < fallbacks.size(); i++) {
            this.prepareModel(fallbacks.get(i));
        }
        ci.cancel();
    }
}
