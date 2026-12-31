package dev.qborder.argon.mixin.item;

import dev.qborder.argon.item.DroppedItemBatcher;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheItemDirtyMixin {
    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void argon$onLightUpdate(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        DroppedItemBatcher.markChunkDirty(pos.x(), pos.z());
    }
}
