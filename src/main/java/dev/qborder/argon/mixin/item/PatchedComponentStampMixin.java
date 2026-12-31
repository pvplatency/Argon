package dev.qborder.argon.mixin.item;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.item.DroppedItemBatcher;
import dev.qborder.argon.item.ItemBatchState;
import net.minecraft.core.component.PatchedDataComponentMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PatchedDataComponentMap.class)
public abstract class PatchedComponentStampMixin implements ItemBatchState.ComponentStamp {
    @Unique
    private int argon$stamp;
    @Unique
    private boolean argon$tracked;

    @Override
    public void argon$markItemTracked() {
        this.argon$tracked = true;
    }

    @Override
    public boolean argon$isItemTracked() {
        return this.argon$tracked;
    }

    @Override
    public int argon$componentStamp() {
        return this.argon$stamp;
    }

    @Inject(method = "ensureMapOwnership", at = @At("HEAD"))
    private void argon$bumpStamp(CallbackInfo ci) {
        this.argon$stamp++;
        if (this.argon$tracked && RenderSystem.isOnRenderThread()) {
            DroppedItemBatcher.markSceneDirty();
        }
    }
}
