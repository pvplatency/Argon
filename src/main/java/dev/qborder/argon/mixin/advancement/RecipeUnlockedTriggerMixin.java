package dev.qborder.argon.mixin.advancement;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.advancement.TriggerDispatch;
import net.minecraft.advancements.triggers.RecipeUnlockedTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeUnlockedTrigger.class)
public abstract class RecipeUnlockedTriggerMixin {
    @Inject(
        method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/crafting/RecipeHolder;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void argonAdv$indexedTrigger(ServerPlayer player, RecipeHolder<?> recipe, CallbackInfo ci) {
        if (!AdvancementConfig.shouldIndexRecipes()) {
            return;
        }
        ci.cancel();
        TriggerDispatch.recipeUnlocked((RecipeUnlockedTrigger) (Object) this, player, recipe);
    }
}
