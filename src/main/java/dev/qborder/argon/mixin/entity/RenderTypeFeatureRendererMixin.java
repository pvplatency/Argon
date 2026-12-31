package dev.qborder.argon.mixin.entity;

//? if =26.2 {
/*import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
*///?} else {
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.oit.OitStage;
import org.jspecify.annotations.Nullable;
//?}
import dev.qborder.argon.entity.EntityInstancedRenderer;
import dev.qborder.argon.item.GenericItemBatcher;
//? if >=26.3 {
import dev.qborder.argon.entity.SingleElementIterator;
import java.util.Iterator;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Redirect;
//?}
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderTypeFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererMixin<Submit extends SubmitNode> {
    //? if >=26.3 {
    @Unique
    private final SingleElementIterator argon$lastGroupIter = new SingleElementIterator();

    @Redirect(
        method = "prepareGroup",
        at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;", ordinal = 0)
    )
    private Iterator<?> argon$onlyLatestGroup(List<?> list) {
        int size = list.size();
        if (size == 0) {
            this.argon$lastGroupIter.resetEmpty();
            return this.argon$lastGroupIter;
        }
        this.argon$lastGroupIter.reset(list.get(size - 1));
        return this.argon$lastGroupIter;
    }
    //?}
    //? if =26.2 {
    /*@Inject(method = "executeGroup", at = @At("HEAD"))
    private void argon$executeInstancedGroup(
        FeatureFrameContext context,
        int groupIndex,
        List<Submit> submits,
        boolean strictlyOrdered,
        CallbackInfo ci
    ) {
        if ((Object) this instanceof ModelFeatureRenderer && EntityInstancedRenderer.hasBatchesForGroup(this, groupIndex)) {
            EntityInstancedRenderer.executeGroupStandalone(groupIndex);
        } else if ((Object) this instanceof ItemFeatureRenderer && GenericItemBatcher.hasBatchesForGroup(this, groupIndex)) {
            GenericItemBatcher.executeGroupStandalone(this, groupIndex);
        }
    }
    *///?} else {
    @Inject(method = "executeGroup", at = @At("HEAD"))
    private void argon$executeInstancedGroup(
        FeatureFrameContext context,
        @Nullable OitStage stage,
        RenderPass renderPass,
        int groupIndex,
        List<Submit> submits,
        boolean strictlyOrdered,
        CallbackInfo ci
    ) {
        if (stage == null && (Object) this instanceof ModelFeatureRenderer && EntityInstancedRenderer.hasBatchesForGroup(this, groupIndex)) {
            EntityInstancedRenderer.executeGroup(groupIndex, renderPass);
        } else if (stage == null && (Object) this instanceof ItemFeatureRenderer && GenericItemBatcher.hasBatchesForGroup(this, groupIndex)) {
            GenericItemBatcher.executeGroup(this, groupIndex, renderPass);
        }
    }
    //?}

    @Inject(method = "finishExecute", at = @At("TAIL"))
    private void argon$finishInstancedExecute(FeatureFrameContext context, CallbackInfo ci) {
        if ((Object) this instanceof ModelFeatureRenderer) {
            EntityInstancedRenderer.finishExecute(this);
        } else if ((Object) this instanceof ItemFeatureRenderer) {
            GenericItemBatcher.finishExecute(this);
        }
    }
}
