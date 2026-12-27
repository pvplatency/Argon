package dev.qborder.argon.mixin.blockentity.blockentity.ext;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityRenderStateExt;

@Mixin(BlockEntityRenderState.class)
public abstract class BlockEntityRenderStateMixin implements BlockEntityRenderStateExt {
    @Unique private boolean isBaked = false;

    @Override public void argonBe$isBaked(boolean isBaked) { this.isBaked = isBaked; }
    @Override public boolean argonBe$isBaked() { return isBaked; }
}
