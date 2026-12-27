package dev.qborder.argon.mixin.locator;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.locator.PendingMaps;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Slot.class)
public class SlotMixin {
    @ModifyReturnValue(method = "mayPickup", at = @At("RETURN"))
    private boolean argon$blockPendingMapPickup(boolean original) {
        if (LocatorConfig.isActive() && LocatorConfig.explorationMaps) {
            Slot self = (Slot) (Object) this;
            if (PendingMaps.isPending(self.getItem())) {
                return false;
            }
        }
        return original;
    }
}
