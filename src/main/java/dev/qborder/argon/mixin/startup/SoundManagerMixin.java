package dev.qborder.argon.mixin.startup;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.startup.SoundContextReuse;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    @WrapOperation(
        method = "apply(Lnet/minecraft/client/sounds/SoundManager$Preparations;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundEngine;reload()V"
        )
    )
    private void argon$markResourceReload(SoundEngine engine, Operation<Void> original) {
        boolean prev = SoundContextReuse.RESOURCE_RELOAD.get();
        SoundContextReuse.RESOURCE_RELOAD.set(Boolean.TRUE);
        try {
            original.call(engine);
        } finally {
            SoundContextReuse.RESOURCE_RELOAD.set(prev);
        }
    }
}
