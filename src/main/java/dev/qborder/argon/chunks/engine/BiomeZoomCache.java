package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import net.minecraft.util.LinearCongruentialGenerator;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

public final class BiomeZoomCache {
    private static final int SLOTS = 8192;
    private static final double[] FIDDLE = new double[1024];
    private static final ThreadLocal<SlotTable> TABLES = ThreadLocal.withInitial(SlotTable::new);
    private static volatile int compatState;

    static {
        for (int i = 0; i < 1024; i++) {
            FIDDLE[i] = ((double) i / 1024.0D - 0.5D) * 0.9D;
        }
    }

    private BiomeZoomCache() {
    }

    public static boolean active() {
        if (!ChunkLoadConfig.enabled) {
            return false;
        }
        int s = compatState;
        if (s == 0) {
            s = checkCompat();
        }
        return s == 1;
    }

    private static synchronized int checkCompat() {
        if (compatState != 0) {
            return compatState;
        }
        String conflict = null;
        try {
            ClassInfo info = ClassInfo.fromCache("net/minecraft/world/level/biome/BiomeManager");
            if (info != null) {
                for (IMixinInfo mixin : info.getAppliedMixins()) {
                    String name = mixin.getClassName();
                    if (name.startsWith("dev.qborder.argon.")) {
                        continue;
                    }
                    ClassInfo mi = ClassInfo.forName(name.replace('.', '/'));
                    if (mi != null && mi.isInterface()) {
                        continue;
                    }
                    conflict = name;
                    break;
                }
            }
        } catch (Throwable ignored) {
            conflict = "mixin info unavailable";
        }
        if (conflict != null) {
            ArgonLog.info("biome zoom cache off ({} modifies BiomeManager)", conflict);
            compatState = 2;
        } else {
            compatState = 1;
        }
        return compatState;
    }

    public static int nearestCorner(long seed, int absX, int absY, int absZ) {
        int parentX = absX >> 2;
        int parentY = absY >> 2;
        int parentZ = absZ >> 2;
        SlotTable table = TABLES.get();
        int slot = (parentX & 7) | ((parentZ & 7) << 3) | ((parentY & 127) << 6);
        long key = (((long) (parentX & 0xFFFFFF) << 36) | ((long) (parentZ & 0xFFFFFF) << 12) | (long) (parentY & 0xFFF)) + 1L;
        int base = slot * 8;
        int[] offsets = table.offsets;
        if (table.keys[slot] != key || table.seeds[slot] != seed) {
            for (int i = 0; i < 8; i++) {
                offsets[base + i] = packCorner(
                    seed,
                    (i & 4) == 0 ? parentX : parentX + 1,
                    (i & 2) == 0 ? parentY : parentY + 1,
                    (i & 1) == 0 ? parentZ : parentZ + 1
                );
            }
            table.keys[slot] = key;
            table.seeds[slot] = seed;
        }
        double fx = (double) (absX & 3) / 4.0D;
        double fy = (double) (absY & 3) / 4.0D;
        double fz = (double) (absZ & 3) / 4.0D;
        int best = 0;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            int packed = offsets[base + i];
            double dx = (i & 4) == 0 ? fx : fx - 1.0D;
            double dy = (i & 2) == 0 ? fy : fy - 1.0D;
            double dz = (i & 1) == 0 ? fz : fz - 1.0D;
            double ox = FIDDLE[packed & 1023];
            double oy = FIDDLE[(packed >>> 10) & 1023];
            double oz = FIDDLE[(packed >>> 20) & 1023];
            double d = square(dz + oz) + square(dy + oy) + square(dx + ox);
            if (bestDist > d) {
                best = i;
                bestDist = d;
            }
        }
        return best;
    }

    private static int packCorner(long seed, int x, int y, int z) {
        long s = LinearCongruentialGenerator.next(seed, x);
        s = LinearCongruentialGenerator.next(s, y);
        s = LinearCongruentialGenerator.next(s, z);
        s = LinearCongruentialGenerator.next(s, x);
        s = LinearCongruentialGenerator.next(s, y);
        s = LinearCongruentialGenerator.next(s, z);
        int ox = (int) ((s >> 24) & 1023L);
        s = LinearCongruentialGenerator.next(s, seed);
        int oy = (int) ((s >> 24) & 1023L);
        s = LinearCongruentialGenerator.next(s, seed);
        int oz = (int) ((s >> 24) & 1023L);
        return ox | (oy << 10) | (oz << 20);
    }

    private static double square(double v) {
        return v * v;
    }

    private static final class SlotTable {
        final long[] keys = new long[SLOTS];
        final long[] seeds = new long[SLOTS];
        final int[] offsets = new int[SLOTS * 8];
    }
}
