package dev.qborder.argon.pregen;

public final class ChunkBatchPlan {
    public enum Shape { SQUARE, CIRCLE }

    private final int batchSizeBlocks;
    private final Axis x;
    private final Axis z;
    private final int tilesPerAxis;
    private final Shape shape;
    private final int centerX;
    private final int centerZ;
    private final long radiusSquared;
    private final int totalChunks;
    private final int totalBatches;
    private volatile boolean ring;
    private volatile int ringBatches = -1;

    private record Axis(int minBlock, int minChunk, int maxChunkExclusive) {
        static Axis around(int centerBlock, int sizeBlocks) {
            int minBlock = centerBlock - sizeBlocks / 2;
            return new Axis(minBlock, Math.floorDiv(minBlock, 16), Math.floorDiv(minBlock + sizeBlocks - 1, 16) + 1);
        }

        int chunks() {
            return maxChunkExclusive - minChunk;
        }
    }

    public ChunkBatchPlan(int worldSizeBlocks, int batchSizeBlocks, int centerBlockX, int centerBlockZ, Shape shape) {
        if (worldSizeBlocks <= 0 || batchSizeBlocks <= 0) {
            throw new IllegalArgumentException("world and batch sizes must be positive");
        }
        this.batchSizeBlocks = batchSizeBlocks;
        this.x = Axis.around(centerBlockX, worldSizeBlocks);
        this.z = Axis.around(centerBlockZ, worldSizeBlocks);
        this.tilesPerAxis = Math.floorDiv(worldSizeBlocks - 1, batchSizeBlocks) + 1;
        this.shape = shape;
        this.centerX = centerBlockX;
        this.centerZ = centerBlockZ;
        long radius = worldSizeBlocks / 2;
        this.radiusSquared = radius * radius;
        if (shape == Shape.SQUARE) {
            this.totalChunks = Math.multiplyExact(x.chunks(), z.chunks());
            this.totalBatches = Math.multiplyExact(tilesPerAxis, tilesPerAxis);
        } else {
            long chunks = 0L;
            for (int cz = z.minChunk(); cz < z.maxChunkExclusive(); cz++) {
                chunks += rowChunks(cz, x.minChunk(), x.maxChunkExclusive());
            }
            int batches = 0;
            for (int tx = 0; tx < tilesPerAxis; tx++) {
                for (int tz = 0; tz < tilesPerAxis; tz++) {
                    if (areaChunks(tile(tx, tz)) > 0) {
                        batches++;
                    }
                }
            }
            this.totalChunks = Math.toIntExact(chunks);
            this.totalBatches = batches;
        }
    }

    public Shape shape() {
        return shape;
    }

    public void coverRing(boolean cover) {
        ring = cover;
        ringBatches = -1;
    }

    public boolean coversRing() {
        return ring;
    }

    public boolean inRing(int cx, int cz) {
        if (containsChunk(cx, cz)) {
            return false;
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dz != 0) && containsChunk(cx + dx, cz + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean generates(int cx, int cz) {
        return containsChunk(cx, cz) || (ring && inRing(cx, cz));
    }

    public int ringChunks(Tile tile) {
        if (!ring) {
            return 0;
        }
        int count = 0;
        for (int cz = tile.minChunkZ(); cz < tile.minChunkZ() + tile.chunksZ(); cz++) {
            for (int cx = tile.minChunkX(); cx < tile.minChunkX() + tile.chunksX(); cx++) {
                if (inRing(cx, cz)) {
                    count++;
                }
            }
        }
        return count;
    }

    public boolean isBatch(Tile tile) {
        return areaChunks(tile) > 0 || ringChunks(tile) > 0;
    }

    public boolean containsChunk(int cx, int cz) {
        if (cx < x.minChunk() || cx >= x.maxChunkExclusive() || cz < z.minChunk() || cz >= z.maxChunkExclusive()) {
            return false;
        }
        return shape == Shape.SQUARE || inCircle(cx, cz);
    }

    private boolean inCircle(int cx, int cz) {
        long dx = 16L * cx + 8L - centerX;
        long dz = 16L * cz + 8L - centerZ;
        return dx * dx + dz * dz <= radiusSquared;
    }

    private int rowChunks(int cz, int minX, int maxX) {
        long dz = 16L * cz + 8L - centerZ;
        long rem = radiusSquared - dz * dz;
        if (rem < 0L) {
            return 0;
        }
        long half = (long) Math.sqrt((double) rem);
        while (half * half > rem) {
            half--;
        }
        while ((half + 1L) * (half + 1L) <= rem) {
            half++;
        }
        long first = -Math.floorDiv(-(centerX - half - 8L), 16L);
        long last = Math.floorDiv(centerX + half - 8L, 16L);
        long from = Math.max(first, minX);
        long to = Math.min(last, maxX - 1L);
        return to < from ? 0 : (int) (to - from + 1L);
    }

    public int totalChunks() {
        return totalChunks;
    }

    public int tilesPerAxis() {
        return tilesPerAxis;
    }

    public int totalBatches() {
        if (!ring) {
            return totalBatches;
        }
        int batches = ringBatches;
        if (batches < 0) {
            batches = 0;
            for (int tx = 0; tx < tilesPerAxis; tx++) {
                for (int tz = 0; tz < tilesPerAxis; tz++) {
                    if (isBatch(tile(tx, tz))) {
                        batches++;
                    }
                }
            }
            ringBatches = batches;
        }
        return batches;
    }

    public int areaChunks(Tile tile) {
        int minX = Math.max(tile.minChunkX(), x.minChunk());
        int maxX = Math.min(tile.minChunkX() + tile.chunksX(), x.maxChunkExclusive());
        int minZ = Math.max(tile.minChunkZ(), z.minChunk());
        int maxZ = Math.min(tile.minChunkZ() + tile.chunksZ(), z.maxChunkExclusive());
        if (minX >= maxX || minZ >= maxZ) {
            return 0;
        }
        if (shape == Shape.SQUARE) {
            return (maxX - minX) * (maxZ - minZ);
        }
        int count = 0;
        for (int cz = minZ; cz < maxZ; cz++) {
            count += rowChunks(cz, minX, maxX);
        }
        return count;
    }

    public Tile tile(int tx, int tz) {
        if (tx < 0 || tx >= tilesPerAxis || tz < 0 || tz >= tilesPerAxis) {
            throw new IndexOutOfBoundsException("tile outside bounds");
        }
        int minX = boundaryChunk(x, tx);
        int minZ = boundaryChunk(z, tz);
        return new Tile(minX, minZ, boundaryChunk(x, tx + 1) - minX, boundaryChunk(z, tz + 1) - minZ);
    }

    private int boundaryChunk(Axis axis, int boundary) {
        if (boundary == tilesPerAxis) {
            return axis.maxChunkExclusive() + (ring ? 1 : 0);
        }
        if (boundary == 0) {
            return axis.minChunk() - (ring ? 1 : 0);
        }
        return Math.floorDiv(axis.minBlock() + boundary * batchSizeBlocks, 16);
    }

    public record Tile(int minChunkX, int minChunkZ, int chunksX, int chunksZ) {
        public int minBlockX() {
            return minChunkX * 16;
        }

        public int minBlockZ() {
            return minChunkZ * 16;
        }

        public int totalChunks() {
            return Math.multiplyExact(chunksX, chunksZ);
        }
    }
}
