package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

public final class ClimateCache {
    private static final ThreadLocal<Entry> LAST = ThreadLocal.withInitial(Entry::new);
    private static volatile int compatState;

    private ClimateCache() {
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
            ClassInfo info = ClassInfo.fromCache("net/minecraft/world/level/biome/Climate$Sampler");
            if (info == null) {
                conflict = "mixin info unavailable";
            } else {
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
            ArgonLog.info("climate cache off ({} modifies Climate$Sampler)", conflict);
            compatState = 2;
        } else {
            compatState = 1;
        }
        return compatState;
    }

    public static Climate.TargetPoint get(Object sampler, int quartX, int quartY, int quartZ) {
        if (!active()) {
            return null;
        }
        Entry e = LAST.get();
        if (e.sampler == sampler && e.x == quartX && e.y == quartY && e.z == quartZ) {
            return e.point;
        }
        return null;
    }

    public static void put(Object sampler, int quartX, int quartY, int quartZ, Climate.TargetPoint point) {
        if (point == null || !active()) {
            return;
        }
        Entry e = LAST.get();
        e.sampler = sampler;
        e.x = quartX;
        e.y = quartY;
        e.z = quartZ;
        e.point = point;
    }

    private static final class Entry {
        Object sampler;
        int x;
        int y;
        int z;
        Climate.TargetPoint point;
    }
}
