package dev.qborder.argon.mixin.blockentity.entity.ext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public abstract class EntityMixin implements EntityExt {
    @Unique private RenderMode renderMode = RenderMode.ENTITY;
    @Unique private RenderMode renderModeDelayed = RenderMode.TERRAIN;
    @Unique private boolean isSupported = false;
    @Unique private boolean hasSpecialRenderer = false;
    @Unique private long timerStart = 0;
    @Unique private int timerDuration = 0;
    @Unique private boolean isEnabled = true;
    @Unique private boolean forceEntity = false;

    @Override public boolean argonBe$isSupported() { return isSupported; }
    @Override public void argonBe$isSupported(boolean bl) {this.isSupported = bl; }

    @Override public RenderMode argonBe$renderMode() { return renderMode; }
    @Override public void argonBe$renderMode(RenderMode mode) {
        if(isEnabled) renderMode = mode;
        renderModeDelayed = mode;
    }

    @Override public RenderMode argonBe$renderModeDelayed() { return renderModeDelayed; }
    @Override public void argonBe$renderModeDelayed(RenderMode mode) { renderModeDelayed = mode; }

    @Override public boolean argonBe$hasSpecialRenderer() { return hasSpecialRenderer; }
    @Override public void argonBe$hasSpecialRenderer(boolean bl) { hasSpecialRenderer = bl; }

    @Override public boolean argonBe$isEnabled() { return isEnabled; }
    @Override public void argonBe$isEnabled(boolean bl) {
        isEnabled = bl;
        if(!isEnabled) renderMode = RenderMode.ENTITY;
    }

    @Override public boolean argonBe$isTimerFinished(){
        if(timerStart == 0) return false;
        else return Minecraft.getInstance().level.getGameTime() - timerStart > timerDuration;
    }

    @Override public void argonBe$setTimer(long start, int duration){
        timerStart = start;
        timerDuration = duration;
    }

    @Override public boolean argonBe$forceEntity() { return forceEntity; }
    @Override public void argonBe$forceEntity(boolean bl) { forceEntity = bl; }
}