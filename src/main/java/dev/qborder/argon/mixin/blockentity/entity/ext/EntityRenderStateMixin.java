package dev.qborder.argon.mixin.blockentity.entity.ext;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import dev.qborder.argon.blockentity.renderer.entity.ext.EntityRenderStateExt;

@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateMixin implements EntityRenderStateExt {
    @Unique private boolean isBaked = false;

    @Override public void argonBe$isBaked(boolean isBaked) { this.isBaked = isBaked; }
    @Override public boolean argonBe$isBaked() { return isBaked; }
}
