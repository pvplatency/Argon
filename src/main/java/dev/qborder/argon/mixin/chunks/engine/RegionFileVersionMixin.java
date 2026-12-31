package dev.qborder.argon.mixin.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RegionFileVersion.class)
public abstract class RegionFileVersionMixin {
    @Inject(method = "wrap(Ljava/io/OutputStream;)Ljava/io/OutputStream;", at = @At("HEAD"), cancellable = true)
    private void argon$fastDeflate(OutputStream out, CallbackInfoReturnable<OutputStream> cir) {
        if (!ChunkLoadConfig.engineActive() || !ChunkLoadConfig.fastAsyncSaving) {
            return;
        }
        if ((Object) this == RegionFileVersion.VERSION_DEFLATE) {
            int level = Math.clamp(ChunkLoadConfig.compressionLevel, 1, 9);
            Deflater deflater = new Deflater(level);
            DeflaterOutputStream compressed = new DeflaterOutputStream(out, deflater, 4096) {
                private boolean ended;

                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        if (!this.ended) {
                            this.ended = true;
                            this.def.end();
                        }
                    }
                }
            };
            cir.setReturnValue(new BufferedOutputStream(compressed, 8192));
        }
    }
}
