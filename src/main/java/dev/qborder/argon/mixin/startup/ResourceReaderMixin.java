package dev.qborder.argon.mixin.startup;

import dev.qborder.argon.startup.StartupConfig;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Resource.class)
public abstract class ResourceReaderMixin {
    @Shadow
    public abstract InputStream open() throws IOException;

    @Inject(method = "openAsReader", at = @At("HEAD"), cancellable = true)
    private void argon$compactReader(CallbackInfoReturnable<BufferedReader> cir) throws IOException {
        if (!StartupConfig.isResourceLookupCacheActive()) {
            return;
        }
        String text;
        try (InputStream in = this.open()) {
            text = argon$readUtf8(in);
        }
        cir.setReturnValue(new BufferedReader(new StringReader(text), Math.clamp(text.length(), 16, 8192)));
    }

    @Unique
    private static String argon$readUtf8(InputStream in) throws IOException {
        int hint = in.available();
        byte[] buf = new byte[hint > 0 && hint < (1 << 26) ? hint + 1 : 1024];
        int len = 0;
        while (true) {
            int n = in.read(buf, len, buf.length - len);
            if (n < 0) {
                break;
            }
            len += n;
            if (len == buf.length) {
                buf = Arrays.copyOf(buf, buf.length * 2);
            }
        }
        return new String(buf, 0, len, StandardCharsets.UTF_8);
    }
}
