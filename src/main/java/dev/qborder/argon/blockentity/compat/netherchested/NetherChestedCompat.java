package dev.qborder.argon.blockentity.compat.netherchested;

import dev.qborder.argon.blockentity.api.registry.RegistryApi;
import dev.qborder.argon.blockentity.registry.Registry;
import dev.qborder.argon.cfg.ArgonLog;
import fuzs.netherchested.common.client.renderer.blockentity.NetherChestRenderer;
import fuzs.netherchested.common.init.ModRegistry;

public class NetherChestedCompat {
    public static void init() {
        RegistryApi.registerBlockEntityType("chest", ModRegistry.NETHER_CHEST_BLOCK_ENTITY_TYPE.value());
        RegistryApi.registerMaterialProvider(ModRegistry.NETHER_CHEST_BLOCK_ENTITY_TYPE.value(), (state) -> NetherChestRenderer.NETHER_CHEST_TEXTURE.withPrefix("entity/chest/"));
        RegistryApi.registerModelLayerLocationProvider(ModRegistry.NETHER_CHEST_BLOCK_ENTITY_TYPE.value(), (state) -> NetherChestRenderer.NETHER_CHEST_MODEL_LAYER_LOCATION);

        ArgonLog.dev("nether chested compat: be={}, block={}",
            Registry.getGroup(ModRegistry.NETHER_CHEST_BLOCK_ENTITY_TYPE.value()),
            Registry.getGroup(ModRegistry.NETHER_CHEST_BLOCK.value().defaultBlockState()));
    }
}
