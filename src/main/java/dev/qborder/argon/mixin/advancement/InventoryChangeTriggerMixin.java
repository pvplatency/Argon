package dev.qborder.argon.mixin.advancement;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.advancement.TriggerDispatch;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryChangeTrigger.class)
public abstract class InventoryChangeTriggerMixin {
    @Inject(
        method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void argonAdv$indexedTrigger(ServerPlayer player, Inventory inventory, ItemStack stack, CallbackInfo ci) {
        if (!AdvancementConfig.shouldIndexInventory()) {
            return;
        }
        ci.cancel();
        TriggerDispatch.inventoryChanged((InventoryChangeTrigger) (Object) this, player, inventory, stack);
    }
}
