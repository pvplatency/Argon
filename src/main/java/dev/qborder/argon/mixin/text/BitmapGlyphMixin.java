package dev.qborder.argon.mixin.text;

import com.mojang.blaze3d.platform.NativeImage;
import dev.qborder.argon.text.GlyphCache;
import net.minecraft.client.gui.font.providers.BitmapProvider;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.client.gui.font.providers.BitmapProvider$Glyph")
public abstract class BitmapGlyphMixin implements GlyphCache.PixelSource {
    @Shadow
    @Final
    private float scale;
    @Shadow
    @Final
    private BitmapProvider.ImageDataHolder imageData;
    @Shadow
    @Final
    private int offsetX;
    @Shadow
    @Final
    private int offsetY;
    @Shadow
    @Final
    private int width;
    @Shadow
    @Final
    private int height;

    @Override
    public GlyphCache.@Nullable Pixels argonText$pixels() {
        NativeImage image = this.imageData.image;
        return image.format() != NativeImage.Format.RGBA || this.scale != 1.0F
            ? null
            : new GlyphCache.ImagePixels(image, this.offsetX, this.offsetY, this.width, this.height);
    }
}
