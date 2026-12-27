package dev.qborder.argon.mixin;

import dev.qborder.argon.cfg.ArgonFeatures;
import dev.qborder.argon.net.ServerIconSaver;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class OnlineServerEntryMixin {
    @Shadow
    @Final
    private ServerData serverData;

    @Inject(method = "updateServerList", at = @At("HEAD"), cancellable = true)
    private void argon$queueIconSave(final CallbackInfo ci) {
        if (!ArgonFeatures.FAST_SERVER_LIST.isEnabled()) {
            return;
        }
        ServerIconSaver.queueSave(this.serverData);
        ci.cancel();
    }
}
