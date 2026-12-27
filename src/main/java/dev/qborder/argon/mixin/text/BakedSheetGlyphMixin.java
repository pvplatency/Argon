package dev.qborder.argon.mixin.text;

import com.mojang.blaze3d.font.UnbakedGlyph;
import dev.qborder.argon.text.GlyphCache;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BakedSheetGlyph.class)
public abstract class BakedSheetGlyphMixin implements GlyphCache.Baked {
    @Shadow
    @Final
    private float left;
    @Shadow
    @Final
    private float up;

    @Unique
    private GlyphCache.PixelSource argonText$source;
    @Unique
    private GlyphCache.Pixels argonText$pixels;
    @Unique
    private UnbakedGlyph.Stitcher argonText$stitcher;
    @Unique
    private BakedGlyph[] argonText$variants;

    @Override
    public void argonText$source(GlyphCache.@Nullable PixelSource source, GlyphCache.@Nullable Pixels pixels, UnbakedGlyph.Stitcher stitcher, boolean original) {
        this.argonText$source = source;
        this.argonText$pixels = pixels;
        this.argonText$stitcher = stitcher;
        this.argonText$variants = original ? new BakedGlyph[GlyphCache.VARIANT_COUNT] : null;
    }

    @Override
    public GlyphCache.@Nullable Pixels argonText$pixels() {
        if (this.argonText$source != null) {
            this.argonText$pixels = this.argonText$source.argonText$pixels();
            this.argonText$source = null;
        }
        return this.argonText$pixels;
    }

    @Override
    public UnbakedGlyph.Stitcher argonText$stitcher() {
        return this.argonText$stitcher;
    }

    @Override
    public float argonText$left() {
        return this.left;
    }

    @Override
    public float argonText$up() {
        return this.up;
    }

    @Override
    public BakedGlyph @Nullable [] argonText$variants() {
        return this.argonText$variants;
    }
}
