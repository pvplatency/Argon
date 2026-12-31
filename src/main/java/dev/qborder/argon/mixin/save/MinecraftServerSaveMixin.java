package dev.qborder.argon.mixin.save;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.qborder.argon.save.BackgroundSaveManager;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerSaveMixin implements BackgroundSaveManager.ServerAccess {
    @Shadow
    @Final
    protected LevelStorageSource.LevelStorageAccess storageSource;

    @Shadow
    private volatile boolean running;

    @Override
    public LevelStorageSource.LevelStorageAccess argon$getStorageSource() {
        return this.storageSource;
    }

    @Override
    public void argon$setRunning(boolean running) {
        this.running = running;
    }

    @Inject(method = "stopServer", at = @At("RETURN"))
    private void argon$onStopped(CallbackInfo ci) {
        if ((Object) this instanceof IntegratedServer server) {
            BackgroundSaveManager.finished(server);
        }
    }

    @WrapWithCondition(
        method = "stopServer",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;saveAll()V"
        )
    )
    private boolean argon$skipDeletedPlayers(PlayerList players) {
        return !BackgroundSaveManager.isDeleted((MinecraftServer) (Object) this);
    }

    @Inject(method = "saveAllChunks", at = @At("HEAD"), cancellable = true)
    private void argon$skipDeletedWorld(boolean silent, boolean flush, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (BackgroundSaveManager.isDeleted((MinecraftServer) (Object) this)) {
            cir.setReturnValue(Boolean.FALSE);
        }
    }
}
