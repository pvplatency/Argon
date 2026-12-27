package dev.qborder.argon.mixin.locator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.entity.animal.dolphin.Dolphin$DolphinSwimToTreasureGoal")
public interface DolphinGoalAccessor {
    @Accessor("stuck")
    void argon$setStuck(boolean stuck);
}
