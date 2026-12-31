package dev.qborder.argon.mixin.save;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.save.BackgroundSaveManager;
import java.nio.file.Path;
import net.minecraft.util.DirectoryLock;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessMixin implements BackgroundSaveManager.SessionAccess {
    @Shadow
    @Final
    DirectoryLock lock;

    @Shadow
    @Final
    LevelStorageSource.LevelDirectory levelDirectory;

    @Shadow
    @Final
    String levelId;

    @Override
    public boolean argon$isLockValid() {
        return this.lock.isValid();
    }

    @Override
    public Path argon$getPath() {
        return this.levelDirectory.path();
    }

    @Inject(method = "makeWorldBackup", at = @At("HEAD"))
    private void argon$awaitBeforeBackup(CallbackInfoReturnable<Long> cir) {
        BackgroundSaveManager.savingServer((LevelStorageSource.LevelStorageAccess) (Object) this)
            .ifPresent(BackgroundSaveManager::await);
    }

    @Inject(method = "saveLevelData(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("HEAD"), cancellable = true)
    private void argon$skipDeletedLevelData(CallbackInfo ci) {
        if (BackgroundSaveManager.isDeleted((LevelStorageSource.LevelStorageAccess) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "deleteLevel", at = @At("TAIL"))
    private void argon$markDeleted(CallbackInfo ci) {
        BackgroundSaveManager.markDeleted((LevelStorageSource.LevelStorageAccess) (Object) this);
    }

    @WrapWithCondition(
        method = "close",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/DirectoryLock;close()V"
        )
    )
    private boolean argon$keepLockWhileBorrowed(DirectoryLock lock) {
        return BackgroundSaveManager.shouldCloseLock((LevelStorageSource.LevelStorageAccess) (Object) this);
    }

    @Inject(method = "checkLock", at = @At("HEAD"))
    private void argon$awaitUnsyncedAccess(CallbackInfo ci) {
        if (Thread.holdsLock(this)) {
            return;
        }
        BackgroundSaveManager.savingServer((LevelStorageSource.LevelStorageAccess) (Object) this).ifPresent(server -> {
            ArgonLog.warn("world {} accessed while saving in background", this.levelId);
            if (!server.isSameThread()) {
                BackgroundSaveManager.await(server);
            }
        });
    }
}
