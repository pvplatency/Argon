package dev.qborder.argon.chunks;

import java.util.Arrays;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;

public final class PaletteReencodeCache {
    private static final int MEMO_SIZE = 256;
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private PaletteReencodeCache() {
    }

    public static <T> int[] reencode(BitStorage storage, Palette<T> oldPalette, Palette<T> newPalette) {
        int size = storage.getSize();
        int[] out = new int[size];
        if (storage.getBits() == 0) {
            PaletteResize<T> dummy = PaletteResize.noResizeExpected();
            int mapped = newPalette.idFor(oldPalette.valueFor(0), dummy);
            if (mapped != 0) {
                Arrays.fill(out, mapped);
            }
            return out;
        }

        Scratch s = SCRATCH.get();
        int[] buf = s.borrow(size);
        storage.unpack(buf);
        PaletteResize<T> dummy = PaletteResize.noResizeExpected();
        int[] memo = s.memo;
        int[] stamps = s.stamps;
        if (++s.stamp == Integer.MAX_VALUE) {
            Arrays.fill(stamps, 0);
            s.stamp = 1;
        }
        int stamp = s.stamp;
        int lastId = -1;
        int lastMapped = -1;
        for (int i = 0; i < size; i++) {
            int id = buf[i];
            int mapped;
            if (id >= 0 && id < MEMO_SIZE) {
                if (stamps[id] == stamp) {
                    mapped = memo[id];
                } else {
                    stamps[id] = stamp;
                    mapped = memo[id] = newPalette.idFor(oldPalette.valueFor(id), dummy);
                }
            } else {
                if (id != lastId) {
                    lastId = id;
                    lastMapped = newPalette.idFor(oldPalette.valueFor(id), dummy);
                }
                mapped = lastMapped;
            }
            out[i] = mapped;
        }
        return out;
    }

    private static final class Scratch {
        private int[] blocks = new int[0];
        private int[] biomes = new int[0];
        private final int[] memo = new int[MEMO_SIZE];
        private final int[] stamps = new int[MEMO_SIZE];
        private int stamp;

        private int[] borrow(int size) {
            if (size == 4096) {
                if (this.blocks.length != 4096) {
                    this.blocks = new int[4096];
                }
                return this.blocks;
            }
            if (size == 64) {
                if (this.biomes.length != 64) {
                    this.biomes = new int[64];
                }
                return this.biomes;
            }
            return new int[size];
        }
    }
}
