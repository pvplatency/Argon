package dev.qborder.argon.mixin.save;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.save.BackgroundSaveConfig;
import dev.qborder.argon.save.BackgroundSaveManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftSaveMixin implements BackgroundSaveManager.ClientAccess {
    @Shadow
    protected abstract void renderFrame(boolean advanceLevel);

    @Override
    public void argon$renderFrame(boolean advanceLevel) {
        this.renderFrame(advanceLevel);
    }

    @WrapOperation(
        method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/server/IntegratedServer;isShutdown()Z"
        )
    )
    private boolean argon$detachServer(IntegratedServer server, Operation<Boolean> original) {
        if (!BackgroundSaveConfig.enabled) {
            return original.call(server);
        }
        BackgroundSaveManager.detach(server);
        return true;
    }

    @WrapWithCondition(
        method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"
        )
    )
    private boolean argon$skipSavingScreen(Gui gui, Screen screen) {
        if (!BackgroundSaveConfig.enabled) {
            return true;
        }
        return !(screen instanceof GenericMessageScreen && screen.getTitle().equals(Gui.SAVING_LEVEL));
    }

    @Inject(method = "exitWorldAndClose", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;disconnectWithProgressScreen()V", shift = At.Shift.AFTER))
    private void argon$awaitOnExit(CallbackInfo ci) {
        if (BackgroundSaveManager.isActive()) {
            BackgroundSaveManager.exitAndAwait();
        }
    }

    @Inject(method = "emergencySaveAndCrash", at = @At("HEAD"))
    private void argon$awaitOnCrash(CallbackInfo ci) {
        if (BackgroundSaveManager.isActive()) {
            BackgroundSaveManager.shutdown();
        }
    }
}
