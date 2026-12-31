package dev.qborder.argon.mixin.save;

import dev.qborder.argon.save.BackgroundSaveManager;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsSaveMixin {
    @Shadow
    @Final
    private LevelStorageSource levelSource;

    @Inject(method = "openWorld", at = @At("HEAD"), cancellable = true)
    private void argon$awaitBeforeJoin(String levelId, Runnable onCancel, CallbackInfo ci) {
        BackgroundSaveManager.savingServer(this.levelSource.getBaseDir().resolve(levelId))
            .ifPresent(server -> BackgroundSaveManager.await(server, ci));
        if (ci.isCancelled()) {
            onCancel.run();
        }
    }
}
