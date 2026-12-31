package dev.qborder.argon.mixin.item;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.item.DroppedItemBatcher;
import dev.qborder.argon.item.ItemBatchState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemEntityStampMixin extends Entity implements ItemBatchState.DropEntityAccess {
    @Unique
    private final ItemBatchState.DropCache argon$dropCache = new ItemBatchState.DropCache();
    @Unique
    private ItemStack argon$checkedStack;
    @Unique
    private int argon$checkedStamp;
    @Unique
    private int argon$checkedTick = Integer.MIN_VALUE;
    @Unique
    private boolean argon$eligible;
    @Unique
    private boolean argon$onFire;

    protected ItemEntityStampMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public ItemBatchState.DropCache argon$dropCache() {
        return this.argon$dropCache;
    }

    @Override
    public boolean argon$dropEligible() {
        ItemStack stack = ((ItemEntity) (Object) this).getItem();
        int stamp = stack.getComponents() instanceof ItemBatchState.ComponentStamp cs ? cs.argon$componentStamp() : 0;
        if (this.argon$checkedTick != this.tickCount || this.argon$checkedStack != stack || this.argon$checkedStamp != stamp) {
            this.argon$checkedStack = stack;
            this.argon$checkedStamp = stamp;
            this.argon$checkedTick = this.tickCount;
            boolean fire = this.getRemainingFireTicks() > 0 || this.getSharedFlag(0);
            this.argon$eligible = !this.isInvisible()
                && !this.hasCustomName()
                && !this.shouldShowName()
                && !(fire && this.displayFireAnimation())
                && !this.isCurrentlyGlowing();
            this.argon$onFire = fire && this.isOnFire();
        }
        return this.argon$eligible;
    }

    @Override
    public boolean argon$dropOnFire() {
        this.argon$dropEligible();
        return this.argon$onFire;
    }

    @Override
    public void argon$invalidateDrop() {
        this.argon$checkedTick = Integer.MIN_VALUE;
    }

    @Inject(method = {"readAdditionalSaveData", "setUnlimitedLifetime", "setExtendedLifetime", "makeFakeItem"}, at = @At("HEAD"))
    private void argon$onDropMutated(CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()) {
            this.argon$invalidateDrop();
            DroppedItemBatcher.markSceneDirty();
        }
    }
}
