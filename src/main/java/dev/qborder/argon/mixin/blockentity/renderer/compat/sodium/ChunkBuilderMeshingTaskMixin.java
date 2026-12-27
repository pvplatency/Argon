package dev.qborder.argon.mixin.blockentity.renderer.compat.sodium;

import java.util.Collection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import dev.qborder.argon.blockentity.util.meshing.SectionMeshingUtil;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

@Pseudo
@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
public abstract class ChunkBuilderMeshingTaskMixin {

    @Unique private final SectionPos sectionPos = ((ChunkBuilderMeshingTask)(Object) this).getRenderSection().getPosition();

    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"))
    private RenderShape argonBe$getRenderShape(BlockState state, Operation<RenderShape> original, @Share("be") LocalRef<BlockEntity> beRef, @Local LevelSlice slice, @Local(ordinal = 0) MutableBlockPos pos){
        RenderShape renderShape = original.call(state);
        if(state.hasBlockEntity()){
            BlockEntity be = slice.getBlockEntity(pos);
            beRef.set(be);
            return SectionMeshingUtil.getCorrectedRenderShape(state, be, sectionPos, renderShape);
        }
        else return renderShape;
    }

    @ModifyArg(
        method = "execute",
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"
        ),
        index = 0
    )
    private BlockStateModel argonBe$wrapRenderModel(BlockStateModel originalModel, BlockState state, BlockPos pos, BlockPos origin, @Share("be") LocalRef<BlockEntity> beRef) {
        return SectionMeshingUtil.getCorrectedModel(state, beRef.get(), originalModel, pos);
    }

    @WrapOperation(
        method = "execute",
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/ExtendedBlockEntityType;shouldRender(Lnet/minecraft/world/level/block/entity/BlockEntityType;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)Z"
        )
    )
    private boolean argonBe$wrapShouldRender(BlockEntityType<?> type, BlockGetter slice, BlockPos pos, BlockEntity be, Operation<Boolean> original) {
        BlockEntityExt ext = (BlockEntityExt) be;
        if(ext != null && ext.argonBe$isEnabled() && (!(ext.argonBe$forceEntity() || !ext.argonBe$isSupported() || ext.argonBe$renderModeDelayed() == RenderMode.ENTITY || ext.argonBe$renderBoth()))) {
            return false;
        }
        return original.call(type, slice, pos, be);
    }

    @Inject(method = "execute", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;release()V"))
    private void argonBe$appendMeshData(CallbackInfoReturnable<ChunkBuildOutput> ci, @Local BlockRenderer blockRenderer, @Local LevelSlice slice){
        if(!BlockEntityConfig.MOD_TOGGLE.getValue()) return;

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

            blockRenderer.renderModel(model, Blocks.AIR.defaultBlockState(), pos, modelOffset);
        }
    }

}