package dev.qborder.argon.mixin.pack;

import dev.qborder.argon.pack.ZipPackCache;
import java.util.zip.ZipFile;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.packs.FilePackResources$SharedZipFileAccess")
public abstract class SharedZipFileAccessMixin {
    @Shadow
    private @Nullable ZipFile zipFile;

    @Inject(method = "close", at = @At("HEAD"))
    private void argon$releaseCopies(CallbackInfo ci) {
        if (this.zipFile != null) {
            ZipPackCache.onClose(this.zipFile);
        }
    }
}
