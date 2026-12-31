package dev.qborder.argon.mixin.item;

import dev.qborder.argon.item.ItemBatchState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
public abstract class ItemModelResolverTagMixin {
    @Inject(method = "updateForTopItem", at = @At("TAIL"))
    private void argon$tagStack(
        ItemStackRenderState state,
        ItemStack stack,
        ItemDisplayContext display,
        Level level,
        ItemOwner owner,
        int seed,
        CallbackInfo ci
    ) {
        ((ItemBatchState.RenderStateTag) state).argon$taggedStack(stack);
    }
}
