package dev.qborder.argon.mixin.startup;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.pack.ZipPackCache;
import dev.qborder.argon.startup.ReloadWorkers;
import dev.qborder.argon.startup.StartupConfig;
import java.util.concurrent.Executor;
import net.minecraft.TracingExecutor;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftReloadExecutorMixin {
    @WrapOperation(
        method = {
            "<init>",
            "reloadResourcePacks(ZLnet/minecraft/client/GameLoadCookie;)Ljava/util/concurrent/CompletableFuture;"
        },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/TracingExecutor;forName(Ljava/lang/String;)Ljava/util/concurrent/Executor;"
        )
    )
    private Executor argon$useReloadPool(TracingExecutor instance, String name, Operation<Executor> original) {
        if (StartupConfig.isDedicatedReloadPoolActive() && "resourceLoad".equals(name)) {
            ZipPackCache.beginReload();
            return ReloadWorkers.getPool();
        }
        return original.call(instance, name);
    }
}
