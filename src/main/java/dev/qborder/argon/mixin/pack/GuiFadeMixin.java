package dev.qborder.argon.mixin.pack;

import dev.qborder.argon.pack.PackConfig;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Gui.class)
public abstract class GuiFadeMixin {
    @ModifyArg(
        method = "lambda$buildInitialScreens$0",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/TitleScreen;<init>(ZLnet/minecraft/client/gui/components/LogoRenderer;)V"
        ),
        index = 0
    )
    private boolean argon$disableTitleFade(boolean fading) {
        return PackConfig.isSkipLoadingFadeActive() ? false : fading;
    }
}
