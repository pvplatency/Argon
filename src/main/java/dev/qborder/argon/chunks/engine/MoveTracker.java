package dev.qborder.argon.chunks.engine;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class MoveTracker {
    public static final class PlayerMotion {
        public final double x;
        public final double y;
        public final double z;
        public final double vx;
        public final double vy;
        public final double vz;
        public final double speedXZ;
        public final double dirX;
        public final double dirZ;
        public final double lookX;
        public final double lookZ;
        public final long tick;

        public PlayerMotion(
            double x, double y, double z,
            double vx, double vy, double vz,
            double lookX, double lookZ,
            long tick
        ) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.speedXZ = Math.sqrt(vx * vx + vz * vz);
            if (speedXZ > 1e-5D) {
                this.dirX = vx / speedXZ;
                this.dirZ = vz / speedXZ;
            } else {
                double lookLen = Math.sqrt(lookX * lookX + lookZ * lookZ);
                this.dirX = lookLen > 1e-5D ? lookX / lookLen : 0.0D;
                this.dirZ = lookLen > 1e-5D ? lookZ / lookLen : 1.0D;
            }
            double lookLen = Math.sqrt(lookX * lookX + lookZ * lookZ);
            this.lookX = lookLen > 1e-5D ? lookX / lookLen : this.dirX;
            this.lookZ = lookLen > 1e-5D ? lookZ / lookLen : this.dirZ;
            this.tick = tick;
        }
    }

    public static final PlayerMotion[] EMPTY_MOTIONS = new PlayerMotion[0];

    private final Map<String, PlayerMotion[]> motionsByDim = new ConcurrentHashMap<>();
    private final Map<Integer, double[]> lastStateById = new ConcurrentHashMap<>();
    private volatile PlayerMotion[] cachedActive = EMPTY_MOTIONS;

    public PlayerMotion recordTick(
        int entityId,
        int dimHash,
        double x,
        double y,
        double z,
        double deltaMovX,
        double deltaMovZ,
        double lookX,
        double lookZ,
        long tick
    ) {
        double[] state = lastStateById.get(entityId);
        double vx;
        double vz;
        if (state == null || (int) state[6] != dimHash) {
            state = new double[]{x, y, z, deltaMovX, deltaMovZ, (double) tick, (double) dimHash};
            lastStateById.put(entityId, state);
            vx = deltaMovX;
            vz = deltaMovZ;
        } else {
            double dt = Math.max(1.0D, (double) (tick - (long) state[5]));
            double rawVx = (x - state[0]) / dt;
            double rawVz = (z - state[2]) / dt;
            double dispSq = rawVx * rawVx + rawVz * rawVz;
            if (dispSq > 25_600.0D) {
                vx = deltaMovX;
                vz = deltaMovZ;
            } else {
                double smoothVx = rawVx * 0.65D + state[3] * 0.35D;
                double smoothVz = rawVz * 0.65D + state[4] * 0.35D;
                if ((deltaMovX * deltaMovX + deltaMovZ * deltaMovZ) > (smoothVx * smoothVx + smoothVz * smoothVz)) {
                    vx = deltaMovX;
                    vz = deltaMovZ;
                } else {
                    vx = smoothVx;
                    vz = smoothVz;
                }
            }
            state[0] = x;
            state[1] = y;
            state[2] = z;
            state[3] = vx;
            state[4] = vz;
            state[5] = (double) tick;
            state[6] = (double) dimHash;
        }
        return new PlayerMotion(x, y, z, vx, 0.0D, vz, lookX, lookZ, tick);
    }

    public void updateDimension(String dimKey, PlayerMotion[] motions) {
        if (dimKey == null) {
            return;
        }
        PlayerMotion[] safe = (motions == null || motions.length == 0) ? EMPTY_MOTIONS : motions;
        if (safe.length > 0) {
            motionsByDim.put(dimKey, safe);
        } else {
            motionsByDim.remove(dimKey);
        }
        refreshCache();
        if (lastStateById.size() > 64) {
            long newestTick = 0L;
            for (double[] s : lastStateById.values()) {
                if ((long) s[5] > newestTick) {
                    newestTick = (long) s[5];
                }
            }
            long cutoff = newestTick - 200L;
            lastStateById.values().removeIf(s -> (long) s[5] < cutoff);
        }
    }

    private void refreshCache() {
        int total = 0;
        int nonEmptyDims = 0;
        PlayerMotion[] single = EMPTY_MOTIONS;
        for (PlayerMotion[] arr : motionsByDim.values()) {
            if (arr != null && arr.length > 0) {
                total += arr.length;
                nonEmptyDims++;
                single = arr;
            }
        }
        if (total == 0) {
            cachedActive = EMPTY_MOTIONS;
            return;
        }
        if (nonEmptyDims == 1) {
            cachedActive = single;
            return;
        }
        PlayerMotion[] combined = new PlayerMotion[total];
        int offset = 0;
        for (PlayerMotion[] arr : motionsByDim.values()) {
            if (arr != null && arr.length > 0) {
                System.arraycopy(arr, 0, combined, offset, arr.length);
                offset += arr.length;
            }
        }
        cachedActive = combined;
    }

    public PlayerMotion[] getMotions(String dimKey) {
        if (dimKey == null) {
            return EMPTY_MOTIONS;
        }
        return motionsByDim.getOrDefault(dimKey, EMPTY_MOTIONS);
    }

    public PlayerMotion[] getAnyActiveMotions() {
        return cachedActive;
    }

    public void clear() {
        motionsByDim.clear();
        lastStateById.clear();
        cachedActive = EMPTY_MOTIONS;
    }
}
