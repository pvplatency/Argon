package dev.qborder.argon.blockentity.util.meshing;

import dev.qborder.argon.blockentity.renderer.blockentity.BlockEntityModelsManager;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import dev.qborder.argon.blockentity.resources.ResourceUtil;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class SectionMeshingUtil {

    private static final BlockEntityModelsManager blockEntityModelsManager = new BlockEntityModelsManager();

    public static RenderShape getCorrectedRenderShape(BlockState state, BlockEntity be, SectionPos sectionPos, RenderShape originalRenderShape){
        if(state.hasBlockEntity() && be != null){
            BlockEntityExt ext = (BlockEntityExt) be;
            if(ext.argonBe$isSupported()) {
                RenderModeManager.updateBlockEntityOnChunkRemesh(ext, sectionPos);
                if(ext.argonBe$isEnabled() && ext.argonBe$renderModeDelayed() == RenderMode.TERRAIN && !ext.argonBe$forceEntity()){
                    return RenderShape.MODEL;
                }
            }
        }
        return originalRenderShape;
    }

    public static BlockStateModel getCorrectedModel(BlockState state, BlockEntity be, BlockStateModel originalModel, BlockPos pos){
        if(state.hasBlockEntity() && be != null){

            BlockStateModel model = originalModel;
            BlockEntityExt ext = (BlockEntityExt) be;

            if(ext.argonBe$renderModeDelayed() != RenderMode.TERRAIN || !ext.argonBe$isSupported() || !ext.argonBe$isEnabled() || ext.argonBe$forceEntity()){
                model = ResourceUtil.getDefaultModel(state);
            }
            else if(ext.argonBe$hasSpecialRenderer()) model = blockEntityModelsManager.getModel(state, originalModel, be);

            if(model == null) model = ResourceUtil.getDefaultModel(state);

            return model;
        }
        else{
            return originalModel;
        }
    }
}
