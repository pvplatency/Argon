package dev.qborder.argon.mixin;

import dev.qborder.argon.cfg.UiConfig;
import dev.qborder.argon.gui.screens.CreditText;
import dev.qborder.argon.gui.widgets.IconButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {

    @Unique
    private Button argon$btn;

    @Inject(method = "init()V", at = @At("TAIL"), require = 0)
    private void argon$onInit(CallbackInfo ci) {
        PauseScreen screen = (PauseScreen) (Object) this;
        this.argon$btn = null;
        if (UiConfig.showBtnPause) {
            Button anchor = IconButton.INSTANCE.findButton(screen, "options", "menu.options");
            if (anchor != null) {
                this.argon$btn = IconButton.INSTANCE.addToScreen(screen, anchor, false, false);
            }
        }
        if (UiConfig.showWatermarkPause) {
            CreditText.INSTANCE.addToPauseScreen(screen);
        }
    }
}
