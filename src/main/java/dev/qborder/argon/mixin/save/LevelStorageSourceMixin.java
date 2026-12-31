package dev.qborder.argon.mixin.save;

import dev.qborder.argon.save.BackgroundSaveManager;
import java.nio.file.Path;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageSource.class)
public abstract class LevelStorageSourceMixin {
    @Shadow
    @Final
    private Path baseDir;

    @Inject(method = {"validateAndCreateAccess", "createAccess"}, require = 2, at = @At("HEAD"))
    private void argon$awaitBeforeOpen(String levelId, CallbackInfoReturnable<LevelStorageSource.LevelStorageAccess> cir) {
        BackgroundSaveManager.savingServer(this.baseDir.resolve(levelId)).ifPresent(BackgroundSaveManager::await);
    }
}
