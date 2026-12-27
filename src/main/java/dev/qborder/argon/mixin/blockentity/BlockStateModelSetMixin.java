package dev.qborder.argon.mixin.blockentity;

import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import dev.qborder.argon.blockentity.config.BlockEntityOption;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.blockentity.renderer.blockentity.BlockEntityModelsManager;
import dev.qborder.argon.blockentity.resources.ResourceUtil;

import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(BlockStateModelSet.class)
public abstract class BlockStateModelSetMixin {

    @Unique private final BlockEntityModelsManager blockEntityModelsManager = new BlockEntityModelsManager();
    @Unique private final Identifier missingTexture = Identifier.tryParse("minecraft:missingno");

    @Shadow
    public Map<BlockState, BlockStateModel> modelByState;

    @Shadow
    private BlockStateModel missingModel;

    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    public BlockStateModel argonBe$getBlockStateModel(BlockStateModel original, BlockState state){
        if (!state.hasBlockEntity() || !BlockEntityConfig.MOD_TOGGLE.getValue()) return original;

        try{ // In case of another mod trying to access the block states before the entity model set is populated
            String group = Registry.getGroup(state);
            if(group == null) return original;

            BlockEntityOption<Boolean> toggle = BlockEntityConfig.GROUP_TOGGLE_SETTINGS.get(group);
            if(toggle != null && !toggle.getValue()) return original;

            BlockStateModel model = ResourceUtil.getModel(state);
            if(model == null){
                if(original == null) original = new BlockEntityStateModel(ResourceUtil.getSprite(missingTexture));
                model = blockEntityModelsManager.getBlockModel(state, original, group);
            }
            if(model != null) return model;
            return original;
        }
        catch(Exception e){
            return original;
        }
    }
}
