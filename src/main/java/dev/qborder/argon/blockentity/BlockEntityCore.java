package dev.qborder.argon.blockentity;

import dev.qborder.argon.blockentity.compat.ModCompat;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.platform.PlatformHelper;
import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.blockentity.resources.loader.SkullPackLoader;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BlockEntityCore {
    public static final String MOD_ID = "argon";
    /** @deprecated use {@link dev.qborder.argon.cfg.ArgonLog} instead */
    @Deprecated
    public static final Logger LOGGER = LoggerFactory.getLogger("Argon/INFO");

    public static final BlockEntityStateModel EMPTY_BAKED_MODEL = new BlockEntityStateModel();
    public static final ModelLayerLocation EMPTY_MODEL_LAYER_LOCATION = new ModelLayerLocation(
        Identifier.tryBuild(MOD_ID, "empty_model_layer"),
        "empty_model_layer"
    );

    private static boolean initialized;

    private BlockEntityCore() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        Registry.init();
        ModCompat.init();
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
            Identifier.tryParse("argon:skulls"),
            new SkullPackLoader()
        );
        PlatformHelper.registerPlatformEvents();
    }
}
