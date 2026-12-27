package dev.qborder.argon.mixin.blockentity.renderer;

import java.util.Collection;
import java.util.Map;

//? if >=26.4 {
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;

import dev.qborder.argon.blockentity.chunk.ChunkTaskHolder;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.renderer.entity.MeshableEntityTracker;
import dev.qborder.argon.blockentity.renderer.entity.MeshableEntityTracker.MeshableEntityData;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import dev.qborder.argon.blockentity.util.meshing.SectionMeshingUtil;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionCompiler.Results;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(SectionCompiler.class)
public abstract class SectionCompilerMixin {

    //? if >=26.4 {
    @Shadow
    protected abstract SectionBufferBuilder getOrBeginLayer(Map<ChunkSectionLayer, SectionBufferBuilder> map, SectionBufferBuilderPack buffer, ChunkSectionLayer layer);
    //?} else {
    /*@Shadow
    protected abstract BufferBuilder getOrBeginLayer(Map<ChunkSectionLayer, BufferBuilder> map, SectionBufferBuilderPack buffer, ChunkSectionLayer layer);
    *///?}

    @ModifyExpressionValue(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private BlockEntity argonBe$getBlockEntity(BlockEntity be, @Share("be") LocalRef<BlockEntity> beRef){
        beRef.set(be);
        return be;
    }

    @WrapOperation(method = "compile", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getRenderShape()Lnet/minecraft/world/level/block/RenderShape;"))
    private RenderShape argonBe$getRenderShape(BlockState state, Operation<RenderShape> original, @Share("be") LocalRef<BlockEntity> beRef, @Local SectionPos sectionPos){
        return SectionMeshingUtil.getCorrectedRenderShape(state, beRef.get(), sectionPos, original.call(state));
    }

    @WrapOperation(
        method = "compile",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock(Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V"
        )
    )
    public void argonBe$wrapRenderModel(ModelBlockRenderer instance, BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockPos pos, BlockState state, BlockStateModel originalModel, long seed, Operation<Void> original, @Share("be") LocalRef<BlockEntity> beRef) {
        BlockStateModel model = SectionMeshingUtil.getCorrectedModel(state, beRef.get(), originalModel, pos);

        original.call(instance, output, x, y, z, level, pos, state, model, seed);
    }

    @Inject(
        method = "compile",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Map;entrySet()Ljava/util/Set;", 
            ordinal = 0
        )
    )
    private void argonBe$appendCustomDataToCutout(
        SectionPos sectionPos, 
        RenderSectionRegion region, 
        VertexSorting vertexSorting, 
        SectionBufferBuilderPack builders, 
        CallbackInfoReturnable<Results> cir,
        //? if >=26.4 {
        @Local(ordinal = 0) Map<ChunkSectionLayer, SectionBufferBuilder> startedLayers,
        //?} else {
        /*@Local(ordinal = 0) Map<ChunkSectionLayer, BufferBuilder> startedLayers,
        *///?}
        @Local(ordinal = 0) ModelBlockRenderer blockRenderer
    ) {
        if(!BlockEntityConfig.MOD_TOGGLE.getValue()) return;

        Collection<MeshableEntityData> entitiesData = MeshableEntityTracker.getMeshableEntities(sectionPos);
        if(entitiesData == null) return;

        //? if >=26.4 {
        SectionBufferBuilder cutoutBuilder = getOrBeginLayer(startedLayers, builders, ChunkSectionLayer.CUTOUT);
        BlockQuadOutput quadOutput = (x, y, z, quad, instance) -> {
            cutoutBuilder.addQuad(x, y, z, quad, instance);
        };
        //?} else {
        /*BufferBuilder cutoutBuilder = getOrBeginLayer(startedLayers, builders, ChunkSectionLayer.CUTOUT);
        BlockQuadOutput quadOutput = (x, y, z, quad, instance) -> {
            cutoutBuilder.putBlockBakedQuad(x, y, z, quad, instance);
        };
        *///?}

        MutableBlockPos pos = new MutableBlockPos();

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
            blockRenderer.tesselateBlock(quadOutput, SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getY()), SectionPos.sectionRelative(pos.getZ()), region, pos, Blocks.AIR.defaultBlockState(), model, 42);
        }
    }
}
