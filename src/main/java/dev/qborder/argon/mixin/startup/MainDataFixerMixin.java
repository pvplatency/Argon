package dev.qborder.argon.mixin.startup;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.startup.StartupConfig;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Main.class)
public abstract class MainDataFixerMixin {
    @WrapOperation(
        method = "main",
        remap = false,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/datafix/DataFixers;optimize(Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;"
        )
    )
    private static CompletableFuture<?> argon$optimizeSchemasAsync(Set<DSL.TypeReference> types, Operation<CompletableFuture<?>> original) {
        if (!StartupConfig.enabled || Runtime.getRuntime().availableProcessors() < 4) {
            return original.call(types);
        }
        CompletableFuture<Object> out = new CompletableFuture<>();
        Thread.ofPlatform().name("argon-dfu").daemon().start(() -> {
            try {
                original.call(types).whenComplete((val, err) -> {
                    if (err != null) {
                        out.completeExceptionally(err);
                    } else {
                        out.complete(val);
                    }
                });
            } catch (Throwable err) {
                ArgonLog.error("dfu schema optimization failed: {}", err.getMessage());
                out.completeExceptionally(err);
                if (err instanceof VirtualMachineError fatal) {
                    throw fatal;
                }
            }
        });
        return out;
    }
}
