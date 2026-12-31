package dev.qborder.argon.mixin.chunks.engine;

import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PoiManager.class)
public abstract class PoiManagerSyncMixin {
    @Shadow
    @Final
    @Mutable
    private LongSet loadedChunks;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argon$syncLoadedChunks(CallbackInfo ci) {
        this.loadedChunks = LongSets.synchronize(this.loadedChunks);
    }
}
