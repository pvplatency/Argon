package dev.qborder.argon.blockentity.compat;

import java.util.Arrays;
import java.util.List;

import dev.qborder.argon.blockentity.BlockEntityCore;
import dev.qborder.argon.blockentity.compat.bclib.BclibCompat;
import dev.qborder.argon.blockentity.compat.echochest.EchoChestCompat;
import dev.qborder.argon.blockentity.compat.emf.EMFCompat;
import dev.qborder.argon.blockentity.compat.entityculling.EntityCullingCompat;
import dev.qborder.argon.blockentity.compat.fancyworldanimations.FancyWorldAnimationsCompat;
import dev.qborder.argon.blockentity.compat.immediatelyfast.ImmediatelyFastCompat;
import dev.qborder.argon.blockentity.compat.iris.IrisCompat;
import dev.qborder.argon.blockentity.compat.lootr.LootrCompat;
import dev.qborder.argon.blockentity.compat.morechestvariants.MoreChestVariantsCompat;
import dev.qborder.argon.blockentity.compat.netherchested.NetherChestedCompat;
import dev.qborder.argon.blockentity.compat.vanillin.VanillinCompat;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.platform.PlatformHelper;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.level.block.state.BlockState;

public class ModCompat {
    private final static boolean isIrisLoaded = PlatformHelper.isModLoaded("iris") || PlatformHelper.isModLoaded("oculus");
    private final static boolean isSodiumLoaded = PlatformHelper.isModLoaded("sodium") || PlatformHelper.isModLoaded("embeddium");
    private static boolean isEMFLoaded = PlatformHelper.isModLoaded("entity_model_features");
    private final static boolean isAmendmentsLoaded = PlatformHelper.isModLoaded("amendments");
    private final static boolean isVanillinLoaded = ((PlatformHelper.isModLoaded("create") || PlatformHelper.isModLoaded("create-fly")) && PlatformHelper.getPlatformName().equals("Fabric")) || PlatformHelper.isModLoaded("vanillin");

    private static final List<String> incompatibleMods = Arrays.asList("optifine","embeddium","optifabric");

    public static void init(){
        runSafe("lootr", () -> LootrCompat.init());
        runSafe("lolmcv", () -> MoreChestVariantsCompat.init());
        runSafe("entityculling", () -> EntityCullingCompat.init());
        runSafe("fwa", () -> FancyWorldAnimationsCompat.init());
        runSafe("netherchested", () -> NetherChestedCompat.init());
        runSafe("echochest", () -> EchoChestCompat.init());
    }

    public static void onWorldLoad(){
        runSafe("bclib", () -> BclibCompat.init());
    }

    private static void runSafe(String modId, Runnable runnable){
        if(PlatformHelper.isModLoaded(modId)) {
            try{
                runnable.run();
            }
            catch(Throwable e){
                BlockEntityCore.LOGGER.warn("Incompatible version of {} used, if you are using the latest one, please report that to Argon. \nError: {}", PlatformHelper.getModName(modId), e);
            }
        }
    }

    public static boolean isIrisLoaded(){
        return isIrisLoaded;
    }

    public static boolean isSodiumLoaded(){
        return isSodiumLoaded;
    }

    public static boolean isEMFLoaded(){
        return isEMFLoaded;
    }

    public static boolean isAmendmentsLoaded(){
        return isAmendmentsLoaded;
    }

    public static boolean isVanillinLoaded(){
        return isVanillinLoaded;
    }

    public static boolean isShadowPass(){
        if(isIrisLoaded()) return IrisCompat.isShadowPass();
        else return false;
    }

    public static void applyEMFRestPose(ModelPart root, BlockState state){
        if(isEMFLoaded() && BlockEntityConfig.EMF_COMPAT.getValue() && state != null) {
            try{
                EMFCompat.applyRestPose(root, state);
            }
            catch(Error e){
                BlockEntityCore.LOGGER.warn("Incompatible version of EMF used, if you are using the latest one, please report that to Argon.");
                isEMFLoaded = false;
            }
        }
    }

    public static boolean isSignTextBufferingEnabled() {
        if(PlatformHelper.isModLoaded("immediatelyfast")) return ImmediatelyFastCompat.isSignTextBufferingEnabled();
        else return false;
    }

    public static void preventConflictsWithVanillin() {
        if(isVanillinLoaded() && BlockEntityConfig.VANILLIN_COMPAT.getValue()) {
            try{
                VanillinCompat.preventConflicts();
            }
            catch(Error e){
                BlockEntityCore.LOGGER.warn("Incompatible version of vanillin used, if you are using the latest one, please report that to Argon.");
            }
        }
    }

    public static boolean isIncompatibilityDetected(){
        for(String mod : incompatibleMods){
            if(PlatformHelper.isModLoaded(mod)) return true;
        }
        return false;
    }

    public static String getIncompatibleMod(){
        for(String mod : incompatibleMods){
            if(PlatformHelper.isModLoaded(mod)) return PlatformHelper.getModName(mod);
        }
        return null;
    }
}
