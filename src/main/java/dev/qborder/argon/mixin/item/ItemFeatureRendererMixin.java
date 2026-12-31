package dev.qborder.argon.mixin.item;

import dev.qborder.argon.item.GenericItemBatcher;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureRendererMixin {
    @ModifyVariable(method = "buildGroup", at = @At("HEAD"), argsOnly = true)
    private List<ItemFeatureRenderer.Submit> argon$batchItems(List<ItemFeatureRenderer.Submit> submits, FeatureFrameContext context) {
        return GenericItemBatcher.collectGroup(this, submits);
    }
}
