package dev.qborder.argon.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.qborder.argon.net.ServerIconSaver;
import net.minecraft.client.multiplayer.ServerList;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerList.class)
public abstract class ServerListMixin {
    @WrapMethod(method = "load")
    private void argon$lockLoad(final Operation<Void> original) {
        synchronized (ServerIconSaver.FILE_LOCK) {
            original.call();
        }
    }

    @WrapMethod(method = "save")
    private void argon$lockSave(final Operation<Void> original) {
        synchronized (ServerIconSaver.FILE_LOCK) {
            original.call();
        }
    }
}
