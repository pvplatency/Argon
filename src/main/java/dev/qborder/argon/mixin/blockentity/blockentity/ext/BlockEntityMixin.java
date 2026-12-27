package dev.qborder.argon.mixin.blockentity.blockentity.ext;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;

@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin implements BlockEntityExt {
    @Unique private RenderMode renderMode = RenderMode.ENTITY;
    @Unique private RenderMode renderModeDelayed = RenderMode.TERRAIN;
    @Unique private boolean isSupported = false;
    @Unique private boolean hasSpecialRenderer = false;
    @Unique private long timerStart = 0;
    @Unique private int timerDuration = 0;
    @Unique private boolean isEnabled = true;
    @Unique private boolean renderBoth = false;
    @Unique private boolean forceEntity = false;
    @Unique private byte specialKind = 0;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argonBe$onInit(CallbackInfo ci) {
        BlockEntity be = (BlockEntity) (Object) this;
        if(be instanceof SignBlockEntity){
            specialKind = 1;
        }
        else if(be instanceof BeaconBlockEntity){
            specialKind = 2;
        }
        else if(be instanceof CampfireBlockEntity){
            specialKind = 3;
        }
        else if(be instanceof ShelfBlockEntity){
            specialKind = 4;
        }
        else if(be instanceof SpawnerBlockEntity){
            specialKind = 5;
        }
        else if(be instanceof VaultBlockEntity){
            specialKind = 6;
        }
        else if(be instanceof BrushableBlockEntity){
            specialKind = 7;
        }
    }

    @Override public boolean argonBe$isSupported() { return isSupported; }
    @Override public void argonBe$isSupported(boolean bl) {
        if(bl && !isSupported && renderModeDelayed == RenderMode.TERRAIN){
            if(!RenderModeManager.canBeTerrain(this)) {
                renderModeDelayed = RenderMode.ENTITY;
            }
        }
        this.isSupported = bl; 
    }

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

    @Override public boolean argonBe$renderBoth() { return renderBoth; }
    @Override public void argonBe$renderBoth(boolean bl) { renderBoth = bl;}

    @Override public boolean argonBe$isTimerFinished(){
        if(timerStart == 0) return false;
        else return Minecraft.getInstance().level != null && Minecraft.getInstance().level.getGameTime() - timerStart > timerDuration;
    }

    @Override public void argonBe$setTimer(long start, int duration){
        timerStart = start;
        timerDuration = duration;
    }

    @Override public byte argonBe$specialKind() { return specialKind; }
    @Override public void argonBe$specialKind(byte b) { specialKind = b; }

    @Override public boolean argonBe$forceEntity() { return forceEntity; }
    @Override public void argonBe$forceEntity(boolean bl) { forceEntity = bl; }
}