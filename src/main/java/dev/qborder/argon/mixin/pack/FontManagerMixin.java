package dev.qborder.argon.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.font.GlyphProvider;
import dev.qborder.argon.pack.PackConfig;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
    @WrapOperation(
        method = "finalizeProviderLoading",
        at = @At(
            value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/IntSet;forEach(Lit/unimi/dsi/fastutil/ints/IntConsumer;)V"
        )
    )
    private void argon$fastFinalizeProviders(
        IntSet supportedGlyphs,
        IntConsumer consumer,
        Operation<Void> original,
        @Local(argsOnly = true) List<GlyphProvider.Conditional> providers
    ) {
        if (!PackConfig.isFastFontsActive()) {
            original.call(supportedGlyphs, consumer);
            return;
        }
        IntSet claimed = new IntOpenHashSet();
        for (int i = providers.size() - 1; i >= 0; i--) {
            GlyphProvider provider = providers.get(i).provider();
            for (int codepoint : provider.getSupportedGlyphs()) {
                if (codepoint == 32 || claimed.contains(codepoint)) {
                    continue;
                }
                if (provider.getGlyph(codepoint) != null) {
                    claimed.add(codepoint);
                }
            }
        }
    }
}
