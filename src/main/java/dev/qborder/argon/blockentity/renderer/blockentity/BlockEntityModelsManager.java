package dev.qborder.argon.blockentity.renderer.blockentity;

import dev.qborder.argon.blockentity.registry.*;
import net.minecraft.world.level.block.RenderShape;
import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;

import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.model.CompositeBlockStateModel;
import dev.qborder.argon.blockentity.registry.SpecialModelGetter.SpecialModelProvider;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import dev.qborder.argon.blockentity.resources.ResourceUtil;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class BlockEntityModelsManager {

    public BlockEntityModelsManager(){}

    public @Nullable BlockStateModel getModel(BlockState state, BlockPos pos, BlockStateModel originalModel, BlockAndTintGetter level){
        if (!state.hasBlockEntity()) return null;
        return getModel(state, originalModel, level.getBlockEntity(pos));
    }

    public @Nullable BlockStateModel getModel(BlockState state, BlockStateModel originalModel, BlockEntity be){

        if (be == null) return null;

        BlockEntityExt ext = (BlockEntityExt)be;
        if (!ext.argonBe$isSupported() || !ext.argonBe$hasSpecialRenderer() || !ext.argonBe$isEnabled()) return null;

        if(ext.argonBe$renderModeDelayed() == RenderMode.TERRAIN){
            String group = Registry.getGroup(state);

            SpecialModelBuilderGetter.SpecialModelBuilder specialModelBuilder = SpecialModelBuilderGetter.getSpecialModelProvider(state, group);

            if(specialModelBuilder != null){
                Object cacheKey = specialModelBuilder.getCacheKey(be);
                BlockStateModel cached = ResourceUtil.getModel(state, cacheKey);
                if(cached != null) return cached;
                BlockStateModel model = specialModelBuilder.build(state, be, ResourceUtil.getDefaultModel(state));
                ResourceUtil.cache(state, cacheKey, model);
                return model;
            }

            SpecialModelProvider specialModelProvider = SpecialModelGetter.getSpecialModelProvider(state, group);

            if(specialModelProvider != null){
                Object cacheKey = specialModelProvider.getCacheKeyProvider().apply(be);
                BlockStateModel cached = ResourceUtil.getModel(state, cacheKey);
                if(cached != null) return cached;

                PoseStack poseStack = new PoseStack();

                ModelLayerLocation layerLocation = specialModelProvider.getModelLayerLocationProvider().apply(state, be);
                if(layerLocation == null) return fail(be);

                TransformationGetter.applyTransformation(state, poseStack, group);

                Identifier material = specialModelProvider.getMaterialProvider().apply(state, be);
                if(material == null) return fail(be);

                BlockStateModel model = new BlockEntityStateModel(layerLocation, material, poseStack, getAmbientOcclusion(group), state, originalModel.particleMaterial());
                if(specialModelProvider.shouldKeepOriginalModel()) model = new CompositeBlockStateModel(model, ResourceUtil.getDefaultModel(state));
                ResourceUtil.cache(state, cacheKey, model);
                return model;
            }
        }

        return originalModel;
    }

    public BlockStateModel getBlockModel(BlockState state, BlockStateModel originalModel, String group) {
        BlockStateModel model = ResourceUtil.getModel(state);
        if(model != null) return model;

        BlockStateModel builtModel = ModelGetter.getModel(state, originalModel, group);
        if(builtModel != null) {
            ResourceUtil.cache(state, builtModel);
            return builtModel;
        }

        PoseStack poseStack = new PoseStack();
        
        ModelLayerLocation layerLocation = ModelLayerLocationGetter.getModelLayerLocation(state, group);
        if(layerLocation == null) return null;

        Identifier material = MaterialGetter.getMaterial(state, group);
        if(material == null) return null;

        TransformationGetter.applyTransformation(state, poseStack, group);

        model = new BlockEntityStateModel(layerLocation, material, poseStack, getAmbientOcclusion(group), state, originalModel.particleMaterial());

        if(state.getRenderShape() == RenderShape.MODEL) model = new CompositeBlockStateModel(model, originalModel);
        ResourceUtil.cache(state, model);
        return model;
    }

    public static boolean getAmbientOcclusion(String group){
        if (group == null) return false;
        return switch (group) {
            case "chest" -> BlockEntityConfig.CHEST_AMBIENT_OCCLUSION.getValue();
            case "banner" -> BlockEntityConfig.BANNER_AMBIENT_OCCLUSION.getValue();
            case "skull" -> BlockEntityConfig.SKULL_AMBIENT_OCCLUSION.getValue();
            case "bell" -> BlockEntityConfig.BELL_AMBIENT_OCCLUSION.getValue();
            case "decorated_pot" -> BlockEntityConfig.DECORATED_POT_AMBIENT_OCCLUSION.getValue();
            case "copper_golem_statue" -> BlockEntityConfig.COPPER_GOLEM_AMBIENT_OCCLUSION.getValue();
            case "shulker_box" -> BlockEntityConfig.SHULKER_BOX_AMBIENT_OCCLUSION.getValue();
            case "sign" -> BlockEntityConfig.SIGN_AMBIENT_OCCLUSION.getValue();
            case "hanging_sign" -> BlockEntityConfig.SIGN_AMBIENT_OCCLUSION.getValue();
            case "bed" -> BlockEntityConfig.BED_AMBIENT_OCCLUSION.getValue();
            case "lectern" -> BlockEntityConfig.LECTERN_AMBIENT_OCCLUSION.getValue();
            default -> false;
        };
    }

    public @Nullable BlockStateModel fail(BlockEntity be){
        ((BlockEntityExt) be).argonBe$hasSpecialRenderer(false);
        ((BlockEntityExt) be).argonBe$renderModeDelayed(RenderMode.ENTITY);
        return null;
    }
}
