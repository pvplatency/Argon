package dev.qborder.argon.mixin.item;

import dev.qborder.argon.item.ItemBatchState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.class)
public abstract class ItemStateTagMixin implements ItemBatchState.RenderStateTag {
    @Unique
    private ItemStack argon$taggedStack = ItemStack.EMPTY;
    @Unique
    private final List<Object> argon$modelTokens = new ArrayList<>();

    @Override
    public ItemStack argon$taggedStack() {
        return this.argon$taggedStack;
    }

    @Override
    public void argon$taggedStack(ItemStack stack) {
        this.argon$taggedStack = stack;
    }

    @Override
    public List<Object> argon$modelTokens() {
        return this.argon$modelTokens;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void argon$clearTag(CallbackInfo ci) {
        this.argon$taggedStack = ItemStack.EMPTY;
        this.argon$modelTokens.clear();
    }

    @Inject(method = "appendModelIdentityElement", at = @At("HEAD"))
    private void argon$recordModelToken(Object element, CallbackInfo ci) {
        this.argon$modelTokens.add(element);
    }
}
