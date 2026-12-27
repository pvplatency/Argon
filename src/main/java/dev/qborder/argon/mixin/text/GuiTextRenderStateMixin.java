package dev.qborder.argon.mixin.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.text.TextEngine;
import dev.qborder.argon.text.TextLayoutCache;
import dev.qborder.argon.text.TextRenderCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiTextRenderState.class)
public abstract class GuiTextRenderStateMixin {
    @Shadow
    private Font.@Nullable PreparedText preparedText;

    @WrapOperation(method = "ensurePrepared", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"))
    private Font.PreparedText argonText$rememberedPrepared(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow, boolean includeEmpty, int background, Operation<Font.PreparedText> original) {
        return TextLayoutCache.prepare(font, text, x, y, color, shadow, includeEmpty, background, original);
    }

    @WrapOperation(method = "ensurePrepared", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font$PreparedText;bounds()Lnet/minecraft/client/gui/navigation/ScreenRectangle;"))
    private ScreenRectangle argonText$cachedBounds(Font.PreparedText prepared, Operation<ScreenRectangle> original) {
        return TextEngine.enabled && (Object) prepared instanceof TextRenderCache.Holder holder
            ? holder.argonText$data().bounds(prepared, original)
            : original.call(prepared);
    }

    @WrapOperation(method = "ensurePrepared", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/navigation/ScreenRectangle;transformMaxBounds(Lorg/joml/Matrix3x2fc;)Lnet/minecraft/client/gui/navigation/ScreenRectangle;"))
    private ScreenRectangle argonText$cachedTransformedBounds(ScreenRectangle bounds, Matrix3x2fc pose, Operation<ScreenRectangle> original) {
        return TextEngine.enabled && (Object) this.preparedText instanceof TextRenderCache.Holder holder
            ? holder.argonText$data().transformedBounds(bounds, pose, original)
            : original.call(bounds, pose);
    }
}
