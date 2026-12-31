package dev.qborder.argon;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.blockentity.BlockEntityCore;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.cfg.ArgonBootstrap;
import dev.qborder.argon.cfg.ArgonFeatures;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ConfigRegistry;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.engine.ChunkEngine;
import dev.qborder.argon.chunks.engine.CpuTopology;
import dev.qborder.argon.chunks.engine.FrameGuard;
import dev.qborder.argon.chunks.engine.TickBudget;
import dev.qborder.argon.cull.EntityCullConfig;
import dev.qborder.argon.cull.EntityCuller;
import dev.qborder.argon.cull.LeafCullConfig;
import dev.qborder.argon.entity.EntityInstancedRenderer;
import dev.qborder.argon.entity.EntityRenderConfig;
import dev.qborder.argon.item.DroppedItemBatcher;
import dev.qborder.argon.item.GenericItemBatcher;
import dev.qborder.argon.item.ItemPipeline;
import dev.qborder.argon.item.ItemRenderConfig;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.locator.StructureLocator;
import dev.qborder.argon.logging.AsyncLogConfig;
import dev.qborder.argon.logging.AsyncLogEngine;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.pack.ZipPackCache;
import dev.qborder.argon.pregen.PregenCommand;
import dev.qborder.argon.pregen.PregenConfig;
import dev.qborder.argon.save.BackgroundSaveConfig;
import dev.qborder.argon.save.BackgroundSaveManager;
import dev.qborder.argon.startup.StartupConfig;
import dev.qborder.argon.text.TextConfig;
import dev.qborder.argon.text.TextEngine;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ArgonClient implements ClientModInitializer {
    public static final String MOD_ID = "argon";
    /** @deprecated use {@link ArgonLog} instead */
    @Deprecated
    public static final Logger LOG = LoggerFactory.getLogger("Argon/INFO");
    private static volatile long lastServerTickStartNs;

    @Override
    public void onInitializeClient() {
        ArgonBootstrap.init();
        ConfigRegistry.register(LeafCullConfig.MODULE);
        ConfigRegistry.register(EntityCullConfig.MODULE);
        ConfigRegistry.register(EntityRenderConfig.MODULE);
        ConfigRegistry.register(ItemRenderConfig.MODULE);
        ConfigRegistry.register(TextConfig.MODULE);
        ConfigRegistry.register(BlockEntityConfig.MODULE);
        ConfigRegistry.register(ChunkLoadConfig.MODULE);
        ConfigRegistry.register(PregenConfig.MODULE);
        ConfigRegistry.register(BackgroundSaveConfig.MODULE);
        ConfigRegistry.register(LocatorConfig.MODULE);
        ConfigRegistry.register(AdvancementConfig.MODULE);
        ConfigRegistry.register(PackConfig.MODULE);
        ConfigRegistry.register(StartupConfig.MODULE);
        ConfigRegistry.register(AsyncLogConfig.MODULE);
        ConfigRegistry.loadAll();
        ArgonFeatures.syncFromConfigs();
        AsyncLogEngine.install();
        TextEngine.init();
        BlockEntityCore.init();
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
            Identifier.fromNamespaceAndPath(MOD_ID, "item_meshes"),
            (ResourceManagerReloadListener) manager -> {
                ZipPackCache.endReload();
                invalidateItemBatches();
            }
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            invalidateItemBatches();
            EntityCuller.clear();
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> PregenCommand.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            StructureLocator.start();
            if (ChunkLoadConfig.engineActive()) {
                ChunkEngine.get().resetSession();
                if (ChunkLoadConfig.adaptiveGovernor) {
                    FrameGuard.get().start(ChunkEngine.get().workerPool().parallelism(), msg -> ArgonLog.dev("{}", msg));
                }
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            StructureLocator.stop();
            ChunkEngine.get().resetSession();
        });
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            if (ChunkLoadConfig.engineActive()) {
                TickBudget.recordOnlinePlayers(server.getPlayerCount());
                TickBudget.claimGovTick(server.getTickCount());
                lastServerTickStartNs = System.nanoTime();
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long start = lastServerTickStartNs;
            if (start == 0L || !ChunkLoadConfig.engineActive()) {
                return;
            }
            double fullMs = (System.nanoTime() - start) / 1_000_000.0D;
            int tick = server.getTickCount();
            TickBudget.recordFullTickMs(tick, fullMs);
            if (ChunkLoadConfig.adaptiveGovernor) {
                FrameGuard.get().onServerTick(tick, Math.max(fullMs, TickBudget.measureEffectiveTickMs(server)));
            }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            BackgroundSaveManager.shutdown();
            EntityInstancedRenderer.close();
            DroppedItemBatcher.invalidate();
            GenericItemBatcher.close();
            ChunkEngine.get().close();
        }, "argon-render-shutdown"));
        ArgonLog.info("initialized (chunkWorkers={}, topo={})", ChunkLoadConfig.activeWorkers, CpuTopology.get().summary());
    }

    private static void invalidateItemBatches() {
        if (RenderSystem.isOnRenderThread()) {
            DroppedItemBatcher.invalidate();
            GenericItemBatcher.invalidate();
            ItemPipeline.invalidate();
        } else {
            Minecraft.getInstance().execute(() -> {
                DroppedItemBatcher.invalidate();
                GenericItemBatcher.invalidate();
                ItemPipeline.invalidate();
            });
        }
    }
}
