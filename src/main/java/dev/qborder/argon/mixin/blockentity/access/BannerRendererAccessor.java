package dev.qborder.argon.mixin.blockentity.access;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.object.banner.BannerFlagModel;
import net.minecraft.client.model.object.banner.BannerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BannerRenderer.class)
public interface BannerRendererAccessor {
    @Accessor("sprites")
    SpriteGetter argonBe$getSprites();

    @Invoker("flagModel")
    BannerFlagModel argonBe$flagModel(BannerBlock.AttachmentType attachment);

    @Invoker("bannerModel")
    BannerModel argonBe$bannerModel(BannerBlock.AttachmentType attachment);

    @Invoker("submitBanner")
    static void argonBe$submitBanner(
        SpriteGetter sprites,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        int light,
        int overlay,
        BannerModel model,
        BannerFlagModel flagModel,
        float phase,
        DyeColor baseColor,
        BannerPatternLayers patterns,
        ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
        int outlineColor
    ) {
        throw new AssertionError();
    }
}
