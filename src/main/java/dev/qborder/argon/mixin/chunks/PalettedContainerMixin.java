package dev.qborder.argon.mixin.chunks;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.PaletteReencodeCache;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PalettedContainer.class)
public abstract class PalettedContainerMixin {
    @WrapMethod(method = "reencodeContents")
    private static <T> int[] argon$reencodeFast(
        BitStorage storage,
        Palette<T> oldPalette,
        Palette<T> newPalette,
        Operation<int[]> original
    ) {
        if (!ChunkLoadConfig.enabled) {
            return original.call(storage, oldPalette, newPalette);
        }
        return PaletteReencodeCache.reencode(storage, oldPalette, newPalette);
    }
}
