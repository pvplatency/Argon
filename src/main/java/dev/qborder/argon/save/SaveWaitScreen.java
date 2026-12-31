package dev.qborder.argon.save;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public final class SaveWaitScreen extends GenericMessageScreen {
    private final @Nullable CallbackInfo cancellable;

    public SaveWaitScreen(Component message, @Nullable CallbackInfo cancellable) {
        super(message);
        this.cancellable = cancellable;
    }

    @Override
    protected void init() {
        super.init();
        if (this.cancellable != null) {
            this.addRenderableWidget(
                Button.builder(CommonComponents.GUI_BACK, btn -> this.onClose())
                    .bounds(this.width - 105, this.height - 25, 100, 20)
                    .build()
            );
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return this.cancellable != null;
    }

    @Override
    public void onClose() {
        super.onClose();
        if (this.cancellable != null) {
            this.cancellable.cancel();
        }
    }
}
