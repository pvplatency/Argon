package dev.qborder.argon.mixin;

import dev.qborder.argon.cfg.UiConfig;
import dev.qborder.argon.gui.screens.CreditText;
import dev.qborder.argon.gui.widgets.IconButton;
import dev.qborder.argon.startup.StartupConfig;
import dev.qborder.argon.startup.StartupTimer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {

    @Unique
    private Button argon$btn;

    @Unique
    private Button argon$anchorBtn;

    @Inject(method = "init()V", at = @At("TAIL"), require = 0)
    private void argon$onInit(CallbackInfo ci) {
        TitleScreen screen = (TitleScreen) (Object) this;
        this.argon$btn = null;
        this.argon$anchorBtn = null;
        if (UiConfig.showBtnTitle) {
            this.argon$anchorBtn = IconButton.INSTANCE.findButton(screen, "accessibility", "options.accessibility");
            this.argon$btn = IconButton.INSTANCE.addToScreen(screen, this.argon$anchorBtn, true, true);
        }
        if (UiConfig.showWatermarkTitle) {
            CreditText.INSTANCE.addToTitleScreen(screen);
        }
        StartupTimer.recordMenuReady();
        if (StartupConfig.isShowStartupTimeActive()) {
            CreditText.INSTANCE.addStartupTime(screen);
        }
    }

    @Inject(method = "tick()V", at = @At("TAIL"), require = 0)
    private void argon$onTick(CallbackInfo ci) {
        if (this.argon$btn == null) {
            return;
        }
        TitleScreen screen = (TitleScreen) (Object) this;
        Button newAnchor = IconButton.INSTANCE.findButton(screen, "accessibility", "options.accessibility");
        if (newAnchor != null && (this.argon$anchorBtn == null || newAnchor.getX() != this.argon$anchorBtn.getX() || newAnchor.getY() != this.argon$anchorBtn.getY())) {
            this.argon$anchorBtn = newAnchor;
            IconButton.INSTANCE.updatePosition(screen, this.argon$btn, newAnchor, true, true);
        }
    }
}
