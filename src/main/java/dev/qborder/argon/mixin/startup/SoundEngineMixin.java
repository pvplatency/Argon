package dev.qborder.argon.mixin.startup;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.audio.DeviceList;
import com.mojang.blaze3d.audio.Library;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.startup.SoundContextReuse;
import dev.qborder.argon.startup.StartupConfig;
import java.util.Objects;
import net.minecraft.client.Options;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Shadow
    @Final
    private Options options;

    @Shadow
    @Final
    private Library library;

    @Shadow
    private boolean loaded;

    @Unique
    private boolean argon$initialized;

    @Unique
    private String argon$activeDevice;

    @Unique
    private boolean argon$activeHrtf;

    @Unique
    private boolean argon$keepContext;

    @WrapMethod(method = "reload")
    private void argon$reuseOpenAlContext(Operation<Void> original) {
        if (!StartupConfig.enabled) {
            original.call();
            return;
        }
        String rawDevice = this.options.soundDevice().get();
        String device = Options.isSoundDeviceDefault(rawDevice) ? null : rawDevice;
        boolean hrtf = this.options.directionalAudio().get();

        if (!SoundContextReuse.RESOURCE_RELOAD.get() && this.loaded && this.argon$initialized) {
            long devPtr = ((LibraryAccessor) this.library).argon$getCurrentDevice();
            String fallback = null;
            if (SoundContextReuse.reopen(devPtr, device, fallback, hrtf) && !this.library.isCurrentDeviceDisconnected()) {
                this.argon$activeDevice = device;
                this.argon$activeHrtf = hrtf;
                ArgonLog.dev("sound reopened device={}", ((LibraryAccessor) this.library).argon$getCurrentDeviceName());
                return;
            }
        }

        boolean prev = this.argon$keepContext;
        this.argon$keepContext = SoundContextReuse.RESOURCE_RELOAD.get()
            && this.loaded
            && this.argon$initialized
            && Objects.equals(device, this.argon$activeDevice)
            && hrtf == this.argon$activeHrtf
            && !this.library.isCurrentDeviceDisconnected();
        try {
            original.call();
        } finally {
            this.argon$keepContext = prev;
        }
    }

    @WrapOperation(
        method = "destroy",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/audio/Library;cleanup()V"
        )
    )
    private void argon$keepLibraryOnReload(Library lib, Operation<Void> original) {
        if (!this.argon$keepContext) {
            original.call(lib);
        }
    }

    @WrapOperation(
        method = "loadLibrary",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/audio/Library;init(Ljava/lang/String;Lcom/mojang/blaze3d/audio/DeviceList;Z)V"
        )
    )
    private void argon$skipInitIfKept(Library lib, String device, DeviceList devices, boolean hrtf, Operation<Void> original) {
        if (!this.argon$keepContext) {
            original.call(lib, device, devices, hrtf);
            this.argon$activeDevice = device;
            this.argon$activeHrtf = hrtf;
            this.argon$initialized = true;
        }
    }
}
