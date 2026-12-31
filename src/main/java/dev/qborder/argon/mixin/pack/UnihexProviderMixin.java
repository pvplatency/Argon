package dev.qborder.argon.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.qborder.argon.pack.FastUnihexReader;
import dev.qborder.argon.pack.PackConfig;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(UnihexProvider.class)
public abstract class UnihexProviderMixin {
    @WrapMethod(method = "readFromStream")
    private static void argon$fastReadUnihex(InputStream input, UnihexProvider.ReaderOutput output, Operation<Void> original) throws IOException {
        if (!PackConfig.isFastFontsActive()) {
            original.call(input, output);
            return;
        }
        FastUnihexReader.read(input, output);
    }
}
