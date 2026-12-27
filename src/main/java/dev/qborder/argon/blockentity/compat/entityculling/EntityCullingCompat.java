package dev.qborder.argon.blockentity.compat.entityculling;

import net.minecraft.client.Minecraft;

import dev.qborder.argon.blockentity.renderer.blockentity.SpecialBlockEntityRenderingManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;

import dev.tr7zw.entityculling.EntityCullingModBase;

public class EntityCullingCompat {
    public static void init() {
        Minecraft.getInstance().submit(() -> EntityCullingModBase.instance.addDynamicBlockEntityWhitelist(
                (be) -> RenderModeManager.isBaked(be) || SpecialBlockEntityRenderingManager.shouldSkipRendering(be)
            )
        );
    }
}
