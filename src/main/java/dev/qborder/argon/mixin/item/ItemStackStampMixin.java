package dev.qborder.argon.mixin.item;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.item.DroppedItemBatcher;
import dev.qborder.argon.item.ItemBatchState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStack.class)
public abstract class ItemStackStampMixin implements ItemBatchState.FoilStamp {
    @Unique
    private int argon$foilTick = Integer.MIN_VALUE;
    @Unique
    private int argon$foilStamp;
    @Unique
    private boolean argon$foilValue;

    @Override
    public boolean argon$cachedFoil(int tick) {
        ItemStack self = (ItemStack) (Object) this;
        int stamp = self.getComponents() instanceof ItemBatchState.ComponentStamp cs ? cs.argon$componentStamp() : 0;
        if (this.argon$foilTick != tick || this.argon$foilStamp != stamp) {
            this.argon$foilTick = tick;
            this.argon$foilStamp = stamp;
            this.argon$foilValue = self.hasFoil();
        }
        return this.argon$foilValue;
    }

    @Inject(method = "setCount", at = @At("HEAD"))
    private void argon$onCountChanged(int count, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.getCount() != count
            && self.getComponents() instanceof ItemBatchState.ComponentStamp cs
            && cs.argon$isItemTracked()
            && RenderSystem.isOnRenderThread()) {
            DroppedItemBatcher.markSceneDirty();
        }
    }
}
