package dev.qborder.argon.mixin;

import dev.qborder.argon.cfg.UiConfig;
import dev.qborder.argon.gui.widgets.IconButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsSubScreen.class)
public abstract class VideoOptionsScreenMixin {

    @Unique
    private Button argon$btn;

    @Unique
    private Button argon$anchorBtn;

    @Inject(method = "init()V", at = @At("TAIL"), require = 0)
    private void argon$onInit(CallbackInfo ci) {
        if (!((Object) this instanceof VideoSettingsScreen)) {
            return;
        }
        VideoSettingsScreen screen = (VideoSettingsScreen) (Object) this;
        this.argon$btn = null;
        this.argon$anchorBtn = null;
        if (UiConfig.showBtnVideoSettings) {
            this.argon$anchorBtn = IconButton.INSTANCE.findButton(screen, "done", "gui.done");
            if (this.argon$anchorBtn != null) {
                this.argon$btn = IconButton.INSTANCE.addToScreen(screen, this.argon$anchorBtn, true, false);
            }
        }
    }

    @Inject(method = "repositionElements()V", at = @At("TAIL"), require = 0)
    private void argon$onRefresh(CallbackInfo ci) {
        if (!((Object) this instanceof VideoSettingsScreen)) {
            return;
        }
        if (this.argon$btn == null) {
            return;
        }
        VideoSettingsScreen screen = (VideoSettingsScreen) (Object) this;
        Button newAnchor = IconButton.INSTANCE.findButton(screen, "done", "gui.done");
        if (newAnchor != null && (this.argon$anchorBtn == null || newAnchor.getX() != this.argon$anchorBtn.getX() || newAnchor.getY() != this.argon$anchorBtn.getY())) {
            this.argon$anchorBtn = newAnchor;
            IconButton.INSTANCE.updatePosition(screen, this.argon$btn, newAnchor, true, false);
        }
    }
}
