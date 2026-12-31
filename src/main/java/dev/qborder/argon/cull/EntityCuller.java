package dev.qborder.argon.cull;

import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class EntityCuller {
    private static final WeakHashMap<Entity, Entry> CACHE = new WeakHashMap<>();
    private static final double NEAR_DIST_SQ = 12.25D;
    private static final double BOX_PAD = 0.15D;
    private static final double MAX_ENTITY_SIZE = 8.0D;
    private static final double CAM_MOVE_SQ = 0.0225D;
    private static final double TARGET_MOVE_SQ = 0.0225D;
    private static final double HIDDEN_CAM_MOVE_SQ = 0.0025D;
    private static final double HIDDEN_TARGET_MOVE_SQ = 0.0025D;
    private static final double RAY_EPS = 1.0E-12D;
    private static final int MAX_STEPS = 768;
    private static final int POINT_COUNT = 27;

    private static ClientLevel cachedLevel;
    private static int testsInFrame;
    private static int camBlockX = Integer.MIN_VALUE;
    private static int camBlockY = Integer.MIN_VALUE;
    private static int camBlockZ = Integer.MIN_VALUE;
    private static boolean camInsideSolid;
    private static boolean camCheckedThisFrame;

    private static final ThreadLocal<BlockPos.MutableBlockPos> SCRATCH_POS =
        ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    private static final ThreadLocal<int[]> SCRATCH_BLOCK =
        ThreadLocal.withInitial(() -> new int[3]);

    private EntityCuller() {
    }

    public static void beginFrame() {
        testsInFrame = 0;
        camCheckedThisFrame = false;
    }

    public static void clear() {
        CACHE.clear();
        cachedLevel = null;
        testsInFrame = 0;
        camCheckedThisFrame = false;
        camInsideSolid = false;
        camBlockX = Integer.MIN_VALUE;
        camBlockY = Integer.MIN_VALUE;
        camBlockZ = Integer.MIN_VALUE;
    }

    public static boolean shouldCull(Entity entity, double camX, double camY, double camZ) {
        if (!EntityCullConfig.enabled) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || entity.level() != level) {
            return false;
        }
        if (isAlwaysVisible(mc, entity)) {
            return false;
        }
        AABB box = entity.getBoundingBox();
        if (box.getSize() > MAX_ENTITY_SIZE) {
            return false;
        }
        if (cachedLevel != level) {
            clear();
            cachedLevel = level;
        }
        long now = System.nanoTime();
        if (isCameraInsideSolid(level, camX, camY, camZ)) {
            return false;
        }
        double cx = (box.minX + box.maxX) * 0.5D;
        double cy = (box.minY + box.maxY) * 0.5D;
        double cz = (box.minZ + box.maxZ) * 0.5D;
        double dx = cx - camX;
        double dy = cy - camY;
        double dz = cz - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        double maxRange = EntityCullConfig.maxRange;
        if (distSq <= NEAR_DIST_SQ || distSq > maxRange * maxRange) {
            return false;
        }
        double minX = box.minX - BOX_PAD;
        double minY = box.minY - BOX_PAD;
        double minZ = box.minZ - BOX_PAD;
        double maxX = box.maxX + BOX_PAD;
        double maxY = box.maxY + BOX_PAD;
        double maxZ = box.maxZ + BOX_PAD;
        if (camX >= minX && camX <= maxX && camY >= minY && camY <= maxY && camZ >= minZ && camZ <= maxZ) {
            return false;
        }
        Entry entry = CACHE.get(entity);
        long refreshNs = EntityCullConfig.refreshMs * 1_000_000L;
        boolean samePos = false;
        if (entry != null) {
            double cDx = camX - entry.camX;
            double cDy = camY - entry.camY;
            double cDz = camZ - entry.camZ;
            double tDx = cx - entry.targetX;
            double tDy = cy - entry.targetY;
            double tDz = cz - entry.targetZ;
            double camDistSq = cDx * cDx + cDy * cDy + cDz * cDz;
            double targetDistSq = tDx * tDx + tDy * tDy + tDz * tDz;
            double camTol = entry.hidden ? HIDDEN_CAM_MOVE_SQ : CAM_MOVE_SQ;
            double targetTol = entry.hidden ? HIDDEN_TARGET_MOVE_SQ : TARGET_MOVE_SQ;
            samePos = camDistSq < camTol && targetDistSq < targetTol;
            if (samePos) {
                long ttl = entry.hidden ? refreshNs : refreshNs * 2L;
                if (now - entry.testedAt < ttl) {
                    if (!entry.hidden) {
                        return false;
                    }
                    if (entry.hasBlocker && isBlockerStillSolid(level, entry)) {
                        return true;
                    }
                }
            }
        }
        if (testsInFrame >= EntityCullConfig.maxTestsPerFrame) {
            return samePos && entry.hidden && entry.hasBlocker && isBlockerStillSolid(level, entry);
        }
        testsInFrame++;
        if (entry == null) {
            entry = new Entry();
            CACHE.put(entity, entry);
        }
        int[] blocker = SCRATCH_BLOCK.get();
        int clearIdx = findClearPoint(level, camX, camY, camZ, minX, minY, minZ, maxX, maxY, maxZ, entry.lastClearIdx, blocker);
        entry.testedAt = now;
        entry.camX = camX;
        entry.camY = camY;
        entry.camZ = camZ;
        entry.targetX = cx;
        entry.targetY = cy;
        entry.targetZ = cz;
        if (clearIdx >= 0) {
            entry.hidden = false;
            entry.hasBlocker = false;
            entry.blockerState = null;
            entry.lastClearIdx = clearIdx;
            return false;
        }
        entry.hidden = true;
        if (blocker[0] != Integer.MIN_VALUE) {
            BlockPos.MutableBlockPos pos = SCRATCH_POS.get();
            pos.set(blocker[0], blocker[1], blocker[2]);
            BlockState state = level.getBlockState(pos);
            entry.hasBlocker = state.isSolidRender();
            entry.blockerX = blocker[0];
            entry.blockerY = blocker[1];
            entry.blockerZ = blocker[2];
            entry.blockerState = state;
        } else {
            entry.hasBlocker = false;
            entry.blockerState = null;
        }
        return true;
    }

    private static boolean isAlwaysVisible(Minecraft mc, Entity entity) {
        if (entity == mc.getCameraEntity() || entity == mc.player) {
            return true;
        }
        if (entity == mc.crosshairPickEntity) {
            return true;
        }
        if (entity.isSpectator() || entity.isOnFire() || entity.isVehicle() || entity.isPassenger()) {
            return true;
        }
        if (mc.shouldEntityAppearGlowing(entity)) {
            return true;
        }
        if (EntityCullConfig.skipNamed && entity.hasCustomName()) {
            return true;
        }
        if (entity instanceof Leashable leashable && leashable.isLeashed()) {
            return true;
        }
        if (entity instanceof EnderDragon) {
            return true;
        }
        return entity instanceof EndCrystal crystal && crystal.getBeamTarget() != null;
    }

    private static boolean isCameraInsideSolid(ClientLevel level, double camX, double camY, double camZ) {
        int bx = Mth.floor(camX);
        int by = Mth.floor(camY);
        int bz = Mth.floor(camZ);
        if (camCheckedThisFrame && bx == camBlockX && by == camBlockY && bz == camBlockZ) {
            return camInsideSolid;
        }
        camCheckedThisFrame = true;
        camBlockX = bx;
        camBlockY = by;
        camBlockZ = bz;
        if (!level.hasChunk(bx >> 4, bz >> 4)) {
            camInsideSolid = false;
            return false;
        }
        BlockPos.MutableBlockPos pos = SCRATCH_POS.get();
        pos.set(bx, by, bz);
        camInsideSolid = level.getBlockState(pos).isSolidRender();
        return camInsideSolid;
    }

    private static boolean isBlockerStillSolid(ClientLevel level, Entry entry) {
        if (!level.hasChunk(entry.blockerX >> 4, entry.blockerZ >> 4)) {
            return false;
        }
        BlockPos.MutableBlockPos pos = SCRATCH_POS.get();
        pos.set(entry.blockerX, entry.blockerY, entry.blockerZ);
        BlockState now = level.getBlockState(pos);
        return now == entry.blockerState && now.isSolidRender();
    }

    private static int findClearPoint(
        ClientLevel level,
        double camX,
        double camY,
        double camZ,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ,
        int preferredIdx,
        int[] outBlocker
    ) {
        double cx = (minX + maxX) * 0.5D;
        double cy = (minY + maxY) * 0.5D;
        double cz = (minZ + maxZ) * 0.5D;
        outBlocker[0] = Integer.MIN_VALUE;
        if (preferredIdx >= 0 && preferredIdx < POINT_COUNT) {
            if (isPointClear(level, camX, camY, camZ, minX, minY, minZ, maxX, maxY, maxZ, cx, cy, cz, preferredIdx, outBlocker)) {
                return preferredIdx;
            }
        }
        for (int idx = 0; idx < POINT_COUNT; idx++) {
            if (idx == preferredIdx) {
                continue;
            }
            if (isPointClear(level, camX, camY, camZ, minX, minY, minZ, maxX, maxY, maxZ, cx, cy, cz, idx, outBlocker)) {
                return idx;
            }
        }
        return -1;
    }

    private static boolean isPointClear(
        ClientLevel level,
        double camX,
        double camY,
        double camZ,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ,
        double cx,
        double cy,
        double cz,
        int idx,
        int[] outBlocker
    ) {
        int gx = idx % 3;
        int gy = (idx / 3) % 3;
        int gz = idx / 9;
        double tx;
        double ty;
        double tz;
        if (idx == 0) {
            tx = cx;
            ty = cy;
            tz = cz;
        } else if (gx == 1 && gy == 1 && gz == 1) {
            tx = minX;
            ty = minY;
            tz = minZ;
        } else {
            tx = gx == 0 ? minX : (gx == 1 ? cx : maxX);
            ty = gy == 0 ? minY : (gy == 1 ? cy : maxY);
            tz = gz == 0 ? minZ : (gz == 1 ? cz : maxZ);
        }
        return clearLine(level, camX, camY, camZ, tx, ty, tz, outBlocker);
    }

    private static boolean clearLine(
        ClientLevel level,
        double fromX,
        double fromY,
        double fromZ,
        double toX,
        double toY,
        double toZ,
        int[] outBlocker
    ) {
        double dx = toX - fromX;
        double dy = toY - fromY;
        double dz = toZ - fromZ;
        int x = Mth.floor(fromX);
        int y = Mth.floor(fromY);
        int z = Mth.floor(fromZ);
        int endX = Mth.floor(toX);
        int endY = Mth.floor(toY);
        int endZ = Mth.floor(toZ);
        int sx = Integer.compare(endX, x);
        int sy = Integer.compare(endY, y);
        int sz = Integer.compare(endZ, z);
        double tx = sx > 0 ? ((x + 1) - fromX) / dx : (sx < 0 ? (fromX - x) / -dx : Double.POSITIVE_INFINITY);
        double ty = sy > 0 ? ((y + 1) - fromY) / dy : (sy < 0 ? (fromY - y) / -dy : Double.POSITIVE_INFINITY);
        double tz = sz > 0 ? ((z + 1) - fromZ) / dz : (sz < 0 ? (fromZ - z) / -dz : Double.POSITIVE_INFINITY);
        double ix = sx == 0 ? Double.POSITIVE_INFINITY : 1.0D / Math.abs(dx);
        double iy = sy == 0 ? Double.POSITIVE_INFINITY : 1.0D / Math.abs(dy);
        double iz = sz == 0 ? Double.POSITIVE_INFINITY : 1.0D / Math.abs(dz);
        BlockPos.MutableBlockPos pos = SCRATCH_POS.get();
        for (int step = 0; step < MAX_STEPS; step++) {
            if (x == endX && y == endY && z == endZ) {
                return true;
            }
            double t = Math.min(tx, Math.min(ty, tz));
            if (tx <= t + RAY_EPS) {
                x += sx;
                tx += ix;
            }
            if (ty <= t + RAY_EPS) {
                y += sy;
                ty += iy;
            }
            if (tz <= t + RAY_EPS) {
                z += sz;
                tz += iz;
            }
            if (x == endX && y == endY && z == endZ) {
                return true;
            }
            if (!level.hasChunk(x >> 4, z >> 4)) {
                return true;
            }
            pos.set(x, y, z);
            if (level.getBlockState(pos).isSolidRender()) {
                if (outBlocker[0] == Integer.MIN_VALUE) {
                    outBlocker[0] = x;
                    outBlocker[1] = y;
                    outBlocker[2] = z;
                }
                return false;
            }
        }
        return true;
    }

    private static final class Entry {
        boolean hidden;
        boolean hasBlocker;
        int blockerX;
        int blockerY;
        int blockerZ;
        BlockState blockerState;
        int lastClearIdx;
        long testedAt;
        double camX;
        double camY;
        double camZ;
        double targetX;
        double targetY;
        double targetZ;
    }
}
