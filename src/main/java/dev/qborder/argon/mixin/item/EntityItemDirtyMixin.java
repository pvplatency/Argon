package dev.qborder.argon.mixin.item;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.item.DroppedItemBatcher;
import dev.qborder.argon.item.ItemBatchState;
import dev.qborder.argon.item.ItemRenderConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityItemDirtyMixin {
    @Inject(method = "setPosRaw", at = @At("HEAD"))
    private void argon$onPosChanged(double x, double y, double z, CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity item
            && RenderSystem.isOnRenderThread()
            && (item.getX() != x || item.getY() != y || item.getZ() != z)) {
            DroppedItemBatcher.markSceneDirty();
        }
    }

    @Inject(method = "setYRot", at = @At("HEAD"))
    private void argon$onYawChanged(float yRot, CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity item
            && RenderSystem.isOnRenderThread()
            && ItemRenderConfig.tumblingDrops
            && item.getYRot() != yRot) {
            DroppedItemBatcher.markSceneDirty();
        }
    }

    @Inject(method = "onSyncedDataUpdated(Lnet/minecraft/network/syncher/EntityDataAccessor;)V", at = @At("HEAD"))
    private void argon$onSyncedData(CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity && RenderSystem.isOnRenderThread()) {
            ((ItemBatchState.DropEntityAccess) this).argon$invalidateDrop();
            DroppedItemBatcher.markSceneDirty();
        }
    }

    @Inject(method = "setRemainingFireTicks", at = @At("HEAD"))
    private void argon$onFireChanged(int fireTicks, CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity item
            && RenderSystem.isOnRenderThread()
            && (item.getRemainingFireTicks() > 0) != (fireTicks > 0)) {
            ((ItemBatchState.DropEntityAccess) this).argon$invalidateDrop();
            DroppedItemBatcher.markSceneDirty();
        }
    }
}
