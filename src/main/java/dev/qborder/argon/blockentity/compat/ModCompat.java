package dev.qborder.argon.blockentity.compat;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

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
import dev.qborder.argon.cfg.ArgonLog;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.level.block.state.BlockState;

public class ModCompat {
    public record TrackedMod(String id, String modId, String nameKey, boolean pausesOverlap) {
    }

    private static final List<TrackedMod> TRACKED_MODS = List.of(
        new TrackedMod("moreculling", "moreculling", "argon.status_list.moreculling", true),
        new TrackedMod("achiopt", "achiopt", "argon.status_list.achiopt", true),
        new TrackedMod("sodium", "sodium", "argon.status_list.sodium", false),
        new TrackedMod("iris", "iris", "argon.status_list.iris", false),
        new TrackedMod("immediatelyfast", "immediatelyfast", "argon.status_list.immediatelyfast", false),
        new TrackedMod("vanillin", "vanillin", "argon.status_list.vanillin", false),
        new TrackedMod("emf", "entity_model_features", "argon.status_list.emf", false),
        new TrackedMod("meteor", "meteor-client", "argon.status_list.meteor", false),
        new TrackedMod("tweakermore", "tweakermore", "argon.status_list.tweakermore", false),
        new TrackedMod("asa", "asa", "argon.status_list.asa", false)
    );

    public static List<TrackedMod> trackedMods() {
        return TRACKED_MODS;
    }

    public static List<TrackedMod> loadedTrackedMods() {
        return TRACKED_MODS.stream()
            .filter(mod -> PlatformHelper.isModLoaded(mod.modId()))
            .toList();
    }

    public static String trackedModNameKey(String modId) {
        for (TrackedMod mod : TRACKED_MODS) {
            if (mod.modId().equals(modId)) {
                return mod.nameKey();
            }
        }
        return modId;
    }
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
                ArgonLog.warn("incompatible version of {} ({})", PlatformHelper.getModName(modId), e.toString());
            }
        }
    }

    private static boolean querySafe(String modId, BooleanSupplier query, boolean fallback) {
        if (!PlatformHelper.isModLoaded(modId)) {
            return fallback;
        }
        try {
            return query.getAsBoolean();
        } catch (Throwable e) {
            ArgonLog.warn("failed querying {} compat ({})", modId, e.getMessage());
            return fallback;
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
        return isIrisLoaded() && querySafe("iris", IrisCompat::isShadowPass, false);
    }

    public static boolean isShaderPackInUse(){
        return isIrisLoaded() && querySafe("iris", IrisCompat::isShaderPackInUse, false);
    }

    public static void applyEMFRestPose(ModelPart root, BlockState state){
        if(isEMFLoaded() && BlockEntityConfig.EMF_COMPAT.getValue() && state != null) {
            try{
                EMFCompat.applyRestPose(root, state);
            }
            catch(Throwable e){
                ArgonLog.warn("incompatible version of EMF, disabling EMF compat ({})", e.getMessage());
                isEMFLoaded = false;
            }
        }
    }

    public static boolean isSignTextBufferingEnabled() {
        return querySafe("immediatelyfast", ImmediatelyFastCompat::isSignTextBufferingEnabled, false);
    }

    public static void preventConflictsWithVanillin() {
        if(isVanillinLoaded() && BlockEntityConfig.VANILLIN_COMPAT.getValue()) {
            try{
                VanillinCompat.preventConflicts();
            }
            catch(Throwable e){
                ArgonLog.warn("incompatible version of vanillin ({})", e.getMessage());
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
