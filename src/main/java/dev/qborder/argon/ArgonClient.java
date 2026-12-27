package dev.qborder.argon;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.blockentity.BlockEntityCore;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.cfg.ArgonBootstrap;
import dev.qborder.argon.cfg.ArgonFeatures;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ConfigRegistry;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.cull.LeafCullConfig;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.locator.StructureLocator;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.startup.StartupConfig;
import dev.qborder.argon.text.TextConfig;
import dev.qborder.argon.text.TextEngine;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ArgonClient implements ClientModInitializer {
    public static final String MOD_ID = "argon";
    public static final Logger LOG = LoggerFactory.getLogger("Argon/INFO");

    @Override
    public void onInitializeClient() {
        ArgonBootstrap.init();
        ConfigRegistry.register(LeafCullConfig.MODULE);
        ConfigRegistry.register(TextConfig.MODULE);
        ConfigRegistry.register(BlockEntityConfig.MODULE);
        ConfigRegistry.register(ChunkLoadConfig.MODULE);
        ConfigRegistry.register(LocatorConfig.MODULE);
        ConfigRegistry.register(AdvancementConfig.MODULE);
        ConfigRegistry.register(PackConfig.MODULE);
        ConfigRegistry.register(StartupConfig.MODULE);
        ConfigRegistry.loadAll();
        ArgonFeatures.syncFromConfigs();
        TextEngine.init();
        BlockEntityCore.init();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> StructureLocator.start());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> StructureLocator.stop());
        ArgonLog.info("initialized");
    }
}
