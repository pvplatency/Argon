package dev.qborder.argon.mixin.blockentity.renderer.compat.vulkanmod;

import java.util.Collection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import dev.qborder.argon.blockentity.chunk.ChunkTaskHolder;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.entity.MeshableEntityTracker;
import dev.qborder.argon.blockentity.renderer.entity.MeshableEntityTracker.MeshableEntityData;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import dev.qborder.argon.blockentity.util.meshing.SectionMeshingUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.vulkanmod.render.chunk.build.RenderRegion;
import net.vulkanmod.render.chunk.build.renderer.BlockRenderer;
import net.vulkanmod.render.chunk.build.task.BuildTask;
import net.vulkanmod.render.chunk.build.task.CompileResult;

@Pseudo
@Mixin(value = BuildTask.class, remap = false)
public abstract class BuildTaskMixin {

    @Shadow RenderRegion region;

    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/chunk/build/RenderRegion;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity argonBe$getBlockEntity(BlockEntity be, @Share("be") LocalRef<BlockEntity> beRef){
        beRef.set(be);
        return be;
    }

    @WrapOperation(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"))
    private RenderShape argonBe$getRenderShape(BlockState state, Operation<RenderShape> original, @Share("be") LocalRef<BlockEntity> beRef, @Local(ordinal = 0) BlockPos startPos){
        return SectionMeshingUtil.getCorrectedRenderShape(state, beRef.get(), SectionPos.of(startPos), original.call(state));
    }

    @Inject(method = "handleBlockEntity", at = @At("HEAD"), cancellable = true)
    private void argonBe$suppressEntityRender(CompileResult compileResult, BlockEntity be, CallbackInfo ci) {
        BlockEntityExt ext = (BlockEntityExt) be;
        if(ext != null && ext.argonBe$isSupported()){
            RenderModeManager.updateBlockEntityOnChunkRemesh(ext, SectionPos.of(be.getBlockPos()));
        }
        if(ext != null && ext.argonBe$isEnabled() && (!(ext.argonBe$forceEntity() || !ext.argonBe$isSupported() || ext.argonBe$renderModeDelayed() == RenderMode.ENTITY || ext.argonBe$renderBoth()))) {
            ci.cancel();
        }
    }

    @Inject(method = "compile", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/chunk/build/RenderRegion;loadBlockStates()V"))
    private void argonBe$appendMeshData(CallbackInfo ci, @Local BlockRenderer blockRenderer, @Local(ordinal = 0) BlockPos startPos){
        if(!BlockEntityConfig.MOD_TOGGLE.getValue()) return;

        SectionPos sectionPos = SectionPos.of(startPos);

        Collection<MeshableEntityData> entitiesData = MeshableEntityTracker.getMeshableEntities(sectionPos);
        if(entitiesData == null) return;

        MutableBlockPos pos = new MutableBlockPos();
        MutableBlockPos modelOffset = new MutableBlockPos();

        for(MeshableEntityData data : entitiesData){
            if(!data.isEnabled()) continue;
            if(data.level() != Minecraft.getInstance().level){
                MeshableEntityTracker.deleteInvalidMeshableEntity(data.id(), data.blockPos());
                continue;
            }
            BlockEntityStateModel model = data.getModel();
            ChunkTaskHolder.addTask(sectionPos, () -> {
                EntityExt ext = ((EntityExt)Minecraft.getInstance().level.getEntity(data.id()));
                if(ext != null) ext.argonBe$renderMode(RenderMode.TERRAIN);
            });
            pos.set(data.blockPos());

            int localX = pos.getX() & 15;
            int localY = pos.getY() & 15;
            int localZ = pos.getZ() & 15;
            modelOffset.set(localX, localY, localZ);

            model.emitQuads(blockRenderer.getEmitter(), this.region, pos, region.getBlockState(pos), RandomSource.create(42), (direction) -> false);
        }
    }
}