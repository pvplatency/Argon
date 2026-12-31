package dev.qborder.argon.entity;

import dev.qborder.argon.cfg.ArgonLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class EntityShadowCache {
    private static final int SETS = 512;
    private static final int SET_MASK = SETS - 1;
    private static final int SIZE = SETS * 2;
    private static final float SHADOW_POWER_FALLOFF_Y = 0.5F;
    private static final float MAX_SHADOW_RADIUS = 32.0F;

    private static final long[] KEYS = new long[SIZE];
    private static final int[] STAMPS = new int[SIZE];
    private static final byte[] STATES = new byte[SIZE];
    private static final VoxelShape[] SHAPES = new VoxelShape[SIZE];
    private static final float[] LIGHT_FACTORS = new float[SIZE];
    private static final byte[] REPLACE_WAY = new byte[SETS];
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos BELOW_POS = new BlockPos.MutableBlockPos();

    private static int frameStamp = 1;
    private static Level cachedLevel;

    private static long devExtractNs = 0L;
    private static int devEntities = 0;
    private static int devHits = 0;
    private static int devMisses = 0;
    private static long devShadowPrepNs = 0L;
    private static int devShadowPieces = 0;

    private EntityShadowCache() {
    }

    public static void beginFrame() {
        frameStamp++;
        if (frameStamp == 0) {
            frameStamp = 1;
            java.util.Arrays.fill(STAMPS, 0);
            java.util.Arrays.fill(REPLACE_WAY, (byte) 0);
        }
    }

    public static void recordShadowPrep(long elapsedNs, int pieces) {
        devShadowPrepNs += elapsedNs;
        devShadowPieces += pieces;
    }

    public static void appendAndResetDevStats(int frames, StringBuilder sb) {
        if (frames <= 0) {
            return;
        }
        sb.append(" shadowExt=").append(String.format("%.3f", (devExtractNs / (double) frames) / 1_000_000.0)).append("ms")
            .append(" ents=").append(devEntities / frames)
            .append(" hits=").append(devHits / frames)
            .append(" miss=").append(devMisses / frames)
            .append(" shadowPrep=").append(String.format("%.3f", (devShadowPrepNs / (double) frames) / 1_000_000.0)).append("ms")
            .append(" pieces=").append(devShadowPieces / frames);
        devExtractNs = 0L;
        devEntities = 0;
        devHits = 0;
        devMisses = 0;
        devShadowPrepNs = 0L;
        devShadowPieces = 0;
    }

    public static void extractShadow(
        EntityRenderState state,
        Minecraft minecraft,
        Level level,
        float rawRadius,
        float strength
    ) {
        boolean dev = ArgonLog.isDevEnabled();
        long t0 = dev ? System.nanoTime() : 0L;

        state.shadowPieces.clear();
        if (!minecraft.options.entityShadows().get() || state.isInvisible) {
            state.shadowRadius = 0.0F;
            if (dev) {
                devExtractNs += System.nanoTime() - t0;
            }
            return;
        }

        float shadowRadius = Math.min(rawRadius, MAX_SHADOW_RADIUS);
        state.shadowRadius = shadowRadius;
        if (shadowRadius <= 0.0F) {
            if (dev) {
                devExtractNs += System.nanoTime() - t0;
            }
            return;
        }

        double distSq = state.distanceToCameraSq;
        float pow = (float) ((1.0D - distSq / 256.0D) * (double) strength);
        if (pow <= 0.0F) {
            if (dev) {
                devExtractNs += System.nanoTime() - t0;
            }
            return;
        }

        if (level != cachedLevel) {
            cachedLevel = level;
            beginFrame();
        }

        int x0 = Mth.floor(state.x - (double) shadowRadius);
        int x1 = Mth.floor(state.x + (double) shadowRadius);
        int z0 = Mth.floor(state.z - (double) shadowRadius);
        int z1 = Mth.floor(state.z + (double) shadowRadius);
        float depth = Math.min(pow / SHADOW_POWER_FALLOFF_Y - 1.0F, shadowRadius);
        int y0 = Mth.floor(state.y - (double) depth);
        int y1 = Mth.floor(state.y);

        ChunkAccess lastChunk = null;
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        int stamp = frameStamp;
        double sx = state.x;
        double sy = state.y;
        double sz = state.z;

        for (int z = z0; z <= z1; z++) {
            int cz = z >> 4;
            for (int x = x0; x <= x1; x++) {
                int cx = x >> 4;
                for (int y = y0; y <= y1; y++) {
                    float powerAtDepth = pow - (float) (sy - (double) y) * SHADOW_POWER_FALLOFF_Y;
                    if (powerAtDepth <= 0.004F) {
                        continue;
                    }

                    long key = BlockPos.asLong(x, y, z);
                    int set = mixSet(key);
                    int s0 = set << 1;
                    int s1 = s0 + 1;
                    byte entryState;
                    VoxelShape shape;
                    float lightFactor;

                    if (STAMPS[s0] == stamp && KEYS[s0] == key) {
                        entryState = STATES[s0];
                        shape = SHAPES[s0];
                        lightFactor = LIGHT_FACTORS[s0];
                        if (dev) {
                            devHits++;
                        }
                    } else if (STAMPS[s1] == stamp && KEYS[s1] == key) {
                        entryState = STATES[s1];
                        shape = SHAPES[s1];
                        lightFactor = LIGHT_FACTORS[s1];
                        if (dev) {
                            devHits++;
                        }
                    } else {
                        if (dev) {
                            devMisses++;
                        }
                        if (lastChunk == null || cx != lastChunkX || cz != lastChunkZ) {
                            POS.set(x, 0, z);
                            lastChunk = level.getChunk(POS);
                            lastChunkX = cx;
                            lastChunkZ = cz;
                        }
                        POS.set(x, y, z);
                        BELOW_POS.set(x, y - 1, z);
                        BlockState belowState = lastChunk.getBlockState(BELOW_POS);
                        entryState = 1;
                        shape = null;
                        lightFactor = 0.0F;

                        if (belowState.getRenderShape() != RenderShape.INVISIBLE) {
                            int brightness = level.getMaxLocalRawBrightness(POS);
                            if (brightness > 3 && belowState.isCollisionShapeFullBlock(lastChunk, BELOW_POS)) {
                                VoxelShape belowShape = belowState.getShape(lastChunk, BELOW_POS);
                                if (!belowShape.isEmpty()) {
                                    entryState = 2;
                                    shape = belowShape;
                                    lightFactor = 0.5F * Lightmap.getBrightness(level.dimensionType(), brightness);
                                }
                            }
                        }

                        int slot;
                        if (STAMPS[s0] != stamp) {
                            slot = s0;
                        } else if (STAMPS[s1] != stamp) {
                            slot = s1;
                        } else {
                            byte way = REPLACE_WAY[set];
                            slot = s0 + (way & 1);
                            REPLACE_WAY[set] = (byte) (way ^ 1);
                        }
                        STAMPS[slot] = stamp;
                        KEYS[slot] = key;
                        STATES[slot] = entryState;
                        SHAPES[slot] = shape;
                        LIGHT_FACTORS[slot] = lightFactor;
                    }

                    if (entryState == 2) {
                        float alpha = Math.clamp(powerAtDepth * lightFactor, 0.0F, 1.0F);
                        if (alpha > 0.002F) {
                            state.shadowPieces.add(new EntityRenderState.ShadowPiece(
                                (float) ((double) x - sx),
                                (float) ((double) y - sy),
                                (float) ((double) z - sz),
                                shape,
                                alpha
                            ));
                        }
                    }
                }
            }
        }

        if (dev) {
            devEntities++;
            devExtractNs += System.nanoTime() - t0;
        }
    }

    private static int mixSet(long key) {
        long h = key ^ (key >>> 32);
        h *= 0x9e3779b97f4a7c15L;
        return (int) (h >>> 55) & SET_MASK;
    }
}
