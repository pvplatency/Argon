package dev.qborder.argon.entity;

import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

public final class EntityLightCache {
    private static final int SIZE = 1024;
    private static final int MASK = SIZE - 1;

    private static final long[] KEYS = new long[SIZE];
    private static final int[] STAMPS = new int[SIZE];
    private static final byte[] BLOCK_LIGHT = new byte[SIZE];
    private static final byte[] SKY_LIGHT = new byte[SIZE];
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private static final ClassValue<Boolean> STANDARD_LIGHT_METHODS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Method blockMethod = type.getDeclaredMethod("getBlockLightLevel", Entity.class, BlockPos.class);
                if (blockMethod.getDeclaringClass() != EntityRenderer.class) {
                    return false;
                }
            } catch (NoSuchMethodException ignored) {
                if (declaresOverride(type, "getBlockLightLevel")) {
                    return false;
                }
            }
            if (declaresOverride(type, "getSkyLightLevel")) {
                return false;
            }
            return true;
        }

        private boolean declaresOverride(Class<?> type, String name) {
            Class<?> current = type;
            while (current != null && current != EntityRenderer.class && current != Object.class) {
                for (Method m : current.getDeclaredMethods()) {
                    if (m.getName().equals(name) && m.getParameterCount() == 2) {
                        return true;
                    }
                }
                current = current.getSuperclass();
            }
            return false;
        }
    };

    private static int frameStamp = 1;
    private static Level cachedLevel;
    private static int devHits = 0;
    private static int devMisses = 0;

    private EntityLightCache() {
    }

    public static void beginFrame() {
        frameStamp++;
        if (frameStamp == 0) {
            frameStamp = 1;
            Arrays.fill(STAMPS, 0);
        }
    }

    public static boolean supportsFastLight(EntityRenderer<?, ?> renderer) {
        return STANDARD_LIGHT_METHODS.get(renderer.getClass());
    }

    public static void appendAndResetDevStats(int frames, StringBuilder sb) {
        if (frames <= 0) {
            return;
        }
        sb.append(" lightHits=").append(devHits / frames)
            .append(" lightMiss=").append(devMisses / frames);
        devHits = 0;
        devMisses = 0;
    }

    public static int getPackedLightCoords(Entity entity, float partialTickTime, boolean dev) {
        Level level = entity.level();
        if (level != cachedLevel) {
            cachedLevel = level;
            beginFrame();
        }
        Vec3 probe = entity.getLightProbePosition(partialTickTime);
        int bx = Mth.floor(probe.x);
        int by = Mth.floor(probe.y);
        int bz = Mth.floor(probe.z);
        long key = BlockPos.asLong(bx, by, bz);
        int slot = mixSlot(key);
        int stamp = frameStamp;

        int blockLight;
        int skyLight;
        if (STAMPS[slot] == stamp && KEYS[slot] == key) {
            blockLight = BLOCK_LIGHT[slot];
            skyLight = SKY_LIGHT[slot];
            if (dev) {
                devHits++;
            }
        } else {
            POS.set(bx, by, bz);
            blockLight = level.getBrightness(LightLayer.BLOCK, POS);
            skyLight = level.getBrightness(LightLayer.SKY, POS);
            STAMPS[slot] = stamp;
            KEYS[slot] = key;
            BLOCK_LIGHT[slot] = (byte) blockLight;
            SKY_LIGHT[slot] = (byte) skyLight;
            if (dev) {
                devMisses++;
            }
        }

        if (entity.isOnFire()) {
            blockLight = 15;
        }
        return LightCoordsUtil.pack(blockLight, skyLight);
    }

    private static int mixSlot(long key) {
        long h = key ^ (key >>> 32);
        h *= 0x9e3779b97f4a7c15L;
        return (int) (h >>> 54) & MASK;
    }
}
