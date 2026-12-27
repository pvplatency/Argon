package dev.qborder.argon.mixin.blockentity.access;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractSignRenderer.class)
public interface AbstractSignRendererAccessor {
    @Invoker("submitSignText")
    void argonBe$submitSignText(SignRenderState state, PoseStack poseStack, SubmitNodeCollector collector, SignText text);
}
