package dev.qborder.argon.mixin.advancement;

import java.util.List;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.triggers.InventoryChangeTrigger.TriggerInstance;
import net.minecraft.advancements.triggers.InventoryChangeTrigger.TriggerInstance.Slots;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TriggerInstance.class)
public abstract class InventoryChangeTriggerInstanceMixin {
    @Shadow
    public abstract Slots slots();

    @Shadow
    public abstract List<ItemPredicate> items();

    @Inject(
        method = "matches(Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;III)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void argonAdv$fastMatch(Inventory inventory, ItemStack changed, int full, int empty, int occupied, CallbackInfoReturnable<Boolean> cir) {
        if (!this.slots().matches(full, empty, occupied)) {
            cir.setReturnValue(false);
            return;
        }
        List<ItemPredicate> required = this.items();
        int size = required.size();
        if (size == 0) {
            cir.setReturnValue(true);
            return;
        }
        if (size == 1) {
            cir.setReturnValue(!changed.isEmpty() && required.get(0).test(changed));
            return;
        }

        boolean[] matched = new boolean[size];
        int remaining = size;
        int len = inventory.getContainerSize();
        for (int i = 0; i < len && remaining > 0; i++) {
            ItemStack slot = inventory.getItem(i);
            if (slot.isEmpty()) {
                continue;
            }
            for (int idx = 0; idx < size; idx++) {
                if (!matched[idx] && required.get(idx).test(slot)) {
                    matched[idx] = true;
                    if (--remaining == 0) {
                        break;
                    }
                }
            }
        }
        cir.setReturnValue(remaining == 0);
    }
}
