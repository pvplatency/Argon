package dev.qborder.argon.blockentity.renderer.misc;

import dev.qborder.argon.blockentity.BlockEntityCore;
import dev.qborder.argon.blockentity.BlockEntityCore;
import dev.qborder.argon.blockentity.api.rendering.MeshingPredicatesAPI;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.chunk.ChunkTaskHolder;
import dev.qborder.argon.blockentity.config.BlockEntityOption;
import dev.qborder.argon.blockentity.registry.*;
import dev.qborder.argon.blockentity.registry.SpecialModelGetter.SpecialModelProvider;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityRenderStateExt;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityRenderStateExt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class RenderModeManager {

    public static void setRenderMode(BlockEntity be, RenderMode mode, BlockPos pos){
        setRenderMode((BlockEntityExt)be, mode, pos);
    }

    public static void setRenderMode(BlockEntityExt ext, RenderMode mode, BlockPos pos){
        if(ext.argonBe$renderMode() != mode) {
            setDirty(pos);
            ext.argonBe$renderMode(mode);
            ext.argonBe$renderModeDelayed(mode);
        }
    }

    public static <T extends BlockEntity> boolean shouldRenderEntity(BlockEntityExt ext){
        return !isBaked(ext) || ext.argonBe$renderBoth();
    }

    public static <T extends BlockEntity> boolean isBaked(T be){
        return isBaked((BlockEntityExt)be);
    }

    public static <T extends Entity> boolean isBaked(EntityExt ext){
        return ext != null && ext.argonBe$isEnabled() && ext.argonBe$renderMode() == RenderMode.TERRAIN && !ext.argonBe$forceEntity() && ext.argonBe$isSupported();
    }

    public static <T extends BlockEntity> void setRenderModeDelayed(T be, RenderMode mode, BlockPos pos){
        setRenderModeDelayed((BlockEntityExt)be, mode, pos);
    }

    public static void setRenderModeDelayed(BlockEntityExt ext, RenderMode mode, BlockPos pos){
        if(ext.argonBe$renderModeDelayed() != mode && (mode != RenderMode.TERRAIN || canBeTerrain(ext))){
            ext.argonBe$renderModeDelayed(mode);
            setDirty(pos);
        }
    }

    public static void setDirty(BlockPos pos){
        Minecraft client = Minecraft.getInstance();
        if(client.level == null) return;
        if (!client.isSameThread()) {
            client.execute(() -> setDirty(pos));
            return;
        }
        client.levelExtractor.blockChanged(pos, 8);
    }

    public static void updateBlockEntityOnChunkRemesh(BlockEntityExt ext, SectionPos pos){
        if(!ext.argonBe$isSupported()) return;
        else if(!BlockEntityConfig.MOD_TOGGLE.getValue()) ext.argonBe$isEnabled(false);
        else{
            String group = Registry.getGroup(((BlockEntity)ext).getType());
            if(group == null) return;
            BlockEntityOption<Boolean> option = BlockEntityConfig.GROUP_TOGGLE_SETTINGS.get(group);
            boolean isConfigEnabled = true;
            if(option != null) isConfigEnabled = option.getValue();

            ext.argonBe$isEnabled(isConfigEnabled && MeshingPredicatesAPI.shouldMesh((BlockEntity)ext));

            if(ext.argonBe$isEnabled()){
                if(ext.argonBe$isTimerFinished()){
                    ChunkTaskHolder.addTask(pos, () -> ext.argonBe$renderMode(RenderMode.TERRAIN));
                }
                if(ext.argonBe$renderMode() != ext.argonBe$renderModeDelayed()){
                    ChunkTaskHolder.addTask(pos, () -> ext.argonBe$renderMode(ext.argonBe$renderModeDelayed()));
                }
            }
        }
    }

    public static boolean canBeTerrain(BlockEntityExt ext){

        if(Minecraft.getInstance().level == null) return false;
        
        BlockEntity be = (BlockEntity)ext;
        BlockState state = be.getBlockState();
        String group = Registry.getGroup(state);

        try {
            SpecialModelProvider customModelProvider = SpecialModelGetter.getSpecialModelProvider(state, group);
            SpecialModelBuilderGetter.SpecialModelBuilder specialModelBuilder = SpecialModelBuilderGetter.getSpecialModelProvider(state, group);

            if (ext.argonBe$hasSpecialRenderer() && (customModelProvider != null || specialModelBuilder != null)) {
                if (specialModelBuilder != null) {

                } else if (customModelProvider != null) {
                    if (customModelProvider.getModelLayerLocationProvider().apply(state, be) == null) return false;
                    if (customModelProvider.getMaterialProvider().apply(state, be) == null) return false;
                }
            } else {
                if (ModelGetter.getModel(state, BlockEntityCore.EMPTY_BAKED_MODEL) != null) {
                    return true;
                } else {
                    if (ModelLayerLocationGetter.getModelLayerLocation(state, group) == null) return false;
                    if (MaterialGetter.getMaterial(state, group) == null) return false;
                }
            }
            return true;
        }
        catch(Exception e){
            BlockEntityCore.LOGGER.warn("Exception while checking if block entity can be rendered as terrain: ", e);
            return false;
        }
    }

    public static enum RenderMode {
        TERRAIN,
        ENTITY
    }
}
