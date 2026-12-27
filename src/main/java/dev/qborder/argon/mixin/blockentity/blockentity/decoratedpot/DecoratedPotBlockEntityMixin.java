package dev.qborder.argon.mixin.blockentity.blockentity.decoratedpot;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
//? if >=26.3 {
import net.minecraft.world.item.ItemStackTemplate;
//?}
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;

@Mixin(DecoratedPotBlockEntity.class)
public abstract class DecoratedPotBlockEntityMixin{

    //? if >=26.3 {
    @Unique PotDecorations defaultPotDecorations = new PotDecorations(Optional.of(new ItemStackTemplate(Items.BRICK)), Optional.of(new ItemStackTemplate(Items.BRICK)), Optional.of(new ItemStackTemplate(Items.BRICK)), Optional.of(new ItemStackTemplate(Items.BRICK)));
    //?} else {
    /*@Unique PotDecorations defaultPotDecorations = new PotDecorations(Items.BRICK, Items.BRICK, Items.BRICK, Items.BRICK);
    *///?}

    @Shadow
    private PotDecorations decorations;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void init(CallbackInfo ci) {

        BlockEntity be = (BlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;

        ext.argonBe$isSupported(Registry.isSupported("decorated_pot", be));
        argonBe$updatePot();
    }

    @Inject(method = "loadAdditional", at = @At("RETURN"))
    public void argonBe$load(CallbackInfo ci) {
        argonBe$updatePot();
    }

    @Inject(method = "applyImplicitComponents", at = @At("RETURN"))
    public void argonBe$applyComponents(CallbackInfo ci) {
        argonBe$updatePot();
    }

    @Inject(method = "triggerEvent", at = @At("RETURN"))
    public void argonBe$triggerEvent(final int event, final int data, CallbackInfoReturnable<Boolean> ci) {
        DecoratedPotBlockEntity be = (DecoratedPotBlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;

        if(!ext.argonBe$isSupported() || !ext.argonBe$isEnabled()) return;

        RenderModeManager.setRenderModeDelayed(ext, RenderMode.ENTITY, be.getBlockPos());
        ext.argonBe$setTimer(be.wobbleStartedAtTick, be.lastWobbleStyle.duration);
    }

    @Inject(method = "getDecorations", at = @At("RETURN"))
    public void argonBe$updateTimer(CallbackInfoReturnable<PotDecorations> cir) {
        DecoratedPotBlockEntity be = (DecoratedPotBlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;

        if(!ext.argonBe$isSupported() || !ext.argonBe$isEnabled()) return;

        if(ext.argonBe$isTimerFinished()) RenderModeManager.setRenderModeDelayed(ext, RenderMode.TERRAIN, be.getBlockPos());
    }

    @Unique
    private void argonBe$updatePot(){
        DecoratedPotBlockEntity be = (DecoratedPotBlockEntity)(Object)this;
        BlockEntityExt ext = (BlockEntityExt)be;
        if(!decorations.equals(PotDecorations.EMPTY) && !decorations.equals(defaultPotDecorations)){
            ext.argonBe$hasSpecialRenderer(true);
        }
        else{
            ext.argonBe$hasSpecialRenderer(false);
        }
    }
}
