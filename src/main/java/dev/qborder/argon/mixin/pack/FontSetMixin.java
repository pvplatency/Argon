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
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FontSet.class)
public abstract class FontSetMixin {
    @WrapOperation(
        method = "selectProviders",
        at = @At(
            value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/IntSet;forEach(Lit/unimi/dsi/fastutil/ints/IntConsumer;)V"
        )
    )
    private void argon$fastSelectProviders(
        IntSet supportedGlyphs,
        IntConsumer consumer,
        Operation<Void> original,
        @Local(ordinal = 1) List<GlyphProvider> selectedProviders
    ) {
        if (!PackConfig.isFastFontsActive()) {
            original.call(supportedGlyphs, consumer);
            return;
        }
        List<GlyphProvider> providers = List.copyOf(selectedProviders);
        IntSet claimed = new IntOpenHashSet(supportedGlyphs.size());
        try {
            for (GlyphProvider provider : providers) {
                selectedProviders.clear();
                selectedProviders.add(provider);
                for (int codepoint : provider.getSupportedGlyphs()) {
                    if (!supportedGlyphs.contains(codepoint) || claimed.contains(codepoint)) {
                        continue;
                    }
                    if (provider.getGlyph(codepoint) == null) {
                        continue;
                    }
                    claimed.add(codepoint);
                    consumer.accept(codepoint);
                }
            }
        } finally {
            selectedProviders.clear();
            selectedProviders.addAll(providers);
        }
    }
}
