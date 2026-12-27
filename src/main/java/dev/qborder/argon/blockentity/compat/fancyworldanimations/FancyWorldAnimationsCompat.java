package dev.qborder.argon.blockentity.compat.fancyworldanimations;

import fr.madu59.fwa.config.SettingsManager;
import dev.qborder.argon.blockentity.api.rendering.MeshingPredicatesAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BellRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.LecternRenderer;

public class FancyWorldAnimationsCompat {
    public static void init(){
        MeshingPredicatesAPI.registerPredicate(blockEntity -> {
            if(!SettingsManager.MOD_TOGGLE.getValue()) return true;
            BlockEntityRenderer<?, ?> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
            if(renderer instanceof BellRenderer){
                return !SettingsManager.BELL_STATE.getValue();
            }
            if(renderer instanceof LecternRenderer){
                return !SettingsManager.LECTERN_STATE.getValue();
            }
//            else if(renderer instanceof HangingSignRenderer){
//                return !BlockEntityConfig.HANGING_SIGN_STATE.getValue();
//            }
            else return true;
        });
    }
}
