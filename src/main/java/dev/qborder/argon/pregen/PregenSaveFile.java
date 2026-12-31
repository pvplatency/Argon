package dev.qborder.argon.pregen;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

public final class PregenSaveFile {
    public static final String FILE_NAME = "argon_pregen.dat";
    private static final int VERSION = 1;
    private static final int REGION_WORDS = 32 * 32 / 64;

    private final Path file;
    private final long seed;
    private final Long2ObjectMap<long[]> regions = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<long[]> early = new Long2ObjectOpenHashMap<>();
    private final boolean seedChanged;
    private boolean hasLastRun;
    private int lastSizeBlocks;
    private ChunkBatchPlan.Shape lastShape = ChunkBatchPlan.Shape.SQUARE;
    private boolean lastStopped;
    private int autoResumes;
    private int lastCenterX;
    private int lastCenterZ;
    private boolean lastCompleted;

    private PregenSaveFile(Path file, long seed, boolean seedChanged) {
        this.file = file;
        this.seed = seed;
        this.seedChanged = seedChanged;
    }

    public static Path fileFor(ServerLevel level) {
        Path root = level.getServer().getWorldPath(LevelResource.ROOT);
        return DimensionType.getStorageFolder(level.dimension(), root).resolve("data").resolve(FILE_NAME).normalize();
    }

    public static PregenSaveFile load(ServerLevel level) throws IOException {
        return load(fileFor(level), level.getSeed());
    }

    public static PregenSaveFile load(Path file, long seed) throws IOException {
        if (!Files.exists(file)) {
            return new PregenSaveFile(file, seed, false);
        }
        CompoundTag tag;
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        if (tag.getLongOr("seed", 0L) != seed) {
            return new PregenSaveFile(file, seed, true);
        }
        PregenSaveFile record = new PregenSaveFile(file, seed, false);
        long[] full = tag.getLongArray("full").orElse(new long[0]);
        for (long region : full) {
            long[] bits = new long[REGION_WORDS];
            Arrays.fill(bits, -1L);
            record.regions.put(region, bits);
        }
        ListTag partial = tag.getListOrEmpty("partial");
        for (int i = 0; i < partial.size(); i++) {
            CompoundTag entry = partial.getCompoundOrEmpty(i);
            long[] bits = entry.getLongArray("chunks").orElse(new long[0]);
            if (bits.length == REGION_WORDS) {
                record.regions.put(entry.getLongOr("region", 0L), bits);
            }
        }
        ListTag earlyList = tag.getListOrEmpty("early");
        for (int i = 0; i < earlyList.size(); i++) {
            CompoundTag entry = earlyList.getCompoundOrEmpty(i);
            long[] bits = entry.getLongArray("chunks").orElse(new long[0]);
            if (bits.length == REGION_WORDS) {
                record.early.put(entry.getLongOr("region", 0L), bits);
            }
        }
        if (tag.getCompound("last_run").isPresent()) {
            CompoundTag last = tag.getCompoundOrEmpty("last_run");
            record.hasLastRun = true;
            record.lastSizeBlocks = last.getIntOr("size_blocks", 0);
            record.lastCenterX = last.getIntOr("center_x", 0);
            record.lastCenterZ = last.getIntOr("center_z", 0);
            record.lastCompleted = last.getBooleanOr("completed", false);
            record.lastShape = "circle".equals(last.getStringOr("shape", "square"))
                ? ChunkBatchPlan.Shape.CIRCLE
                : ChunkBatchPlan.Shape.SQUARE;
            record.lastStopped = last.getBooleanOr("stopped", false);
            record.autoResumes = last.getIntOr("auto_resumes", 0);
        }
        return record;
    }

    public static boolean delete(ServerLevel level) throws IOException {
        return Files.deleteIfExists(fileFor(level));
    }

    public Path file() {
        return file;
    }

    public boolean seedChanged() {
        return seedChanged;
    }

    public synchronized boolean isDone(int cx, int cz) {
        long[] bits = regions.get(ChunkPos.pack(cx >> 5, cz >> 5));
        int bit = bitIndex(cx, cz);
        return bits != null && (bits[bit >>> 6] & (1L << bit)) != 0L;
    }

    public synchronized LongSet doneAmong(long[] positions) {
        LongSet done = new LongOpenHashSet();
        for (long pos : positions) {
            if (isDone(ChunkPos.getX(pos), ChunkPos.getZ(pos))) {
                done.add(pos);
            }
        }
        return done;
    }

    public synchronized void markDone(Iterable<ChunkPos> positions) {
        for (ChunkPos pos : positions) {
            long[] bits = regions.computeIfAbsent(ChunkPos.pack(pos.x() >> 5, pos.z() >> 5), k -> new long[REGION_WORDS]);
            int bit = bitIndex(pos.x(), pos.z());
            bits[bit >>> 6] |= 1L << bit;
        }
    }

    public synchronized void markEarly(Iterable<ChunkPos> positions) {
        for (ChunkPos pos : positions) {
            long[] bits = early.computeIfAbsent(ChunkPos.pack(pos.x() >> 5, pos.z() >> 5), k -> new long[REGION_WORDS]);
            int bit = bitIndex(pos.x(), pos.z());
            bits[bit >>> 6] |= 1L << bit;
        }
    }

    public synchronized boolean savedEarly(int cx, int cz) {
        long[] bits = early.get(ChunkPos.pack(cx >> 5, cz >> 5));
        int bit = bitIndex(cx, cz);
        return bits != null && (bits[bit >>> 6] & (1L << bit)) != 0L;
    }

    public synchronized void forget(ChunkBatchPlan plan) {
        forgetMap(regions, plan);
        forgetMap(early, plan);
    }

    private static void forgetMap(Long2ObjectMap<long[]> map, ChunkBatchPlan plan) {
        var it = map.long2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            Long2ObjectMap.Entry<long[]> entry = it.next();
            int rx = ChunkPos.getX(entry.getLongKey());
            int rz = ChunkPos.getZ(entry.getLongKey());
            long[] bits = entry.getValue();
            for (int x = 0; x < 32; x++) {
                for (int z = 0; z < 32; z++) {
                    if (!plan.containsChunk((rx << 5) | x, (rz << 5) | z)) {
                        continue;
                    }
                    int bit = bitIndex(x, z);
                    bits[bit >>> 6] &= ~(1L << bit);
                }
            }
            boolean empty = true;
            for (long word : bits) {
                if (word != 0L) {
                    empty = false;
                    break;
                }
            }
            if (empty) {
                it.remove();
            }
        }
    }

    public synchronized long doneChunks() {
        long count = 0L;
        for (long[] bits : regions.values()) {
            for (long word : bits) {
                count += Long.bitCount(word);
            }
        }
        return count;
    }

    public synchronized void setLastRun(int sizeBlocks, int cx, int cz, ChunkBatchPlan.Shape shape, boolean completed) {
        hasLastRun = true;
        lastSizeBlocks = sizeBlocks;
        lastShape = shape;
        lastCenterX = cx;
        lastCenterZ = cz;
        lastCompleted = completed;
    }

    public synchronized boolean hasLastRun() {
        return hasLastRun;
    }

    public synchronized int lastSizeBlocks() {
        return lastSizeBlocks;
    }

    public synchronized ChunkBatchPlan.Shape lastShape() {
        return lastShape;
    }

    public synchronized boolean lastStopped() {
        return lastStopped;
    }

    public synchronized void setLastStopped(boolean stopped) {
        lastStopped = stopped;
    }

    public synchronized int autoResumes() {
        return autoResumes;
    }

    public synchronized void countAutoResume() {
        autoResumes++;
    }

    public synchronized void clearAutoResumes() {
        autoResumes = 0;
    }

    public synchronized int lastCenterX() {
        return lastCenterX;
    }

    public synchronized int lastCenterZ() {
        return lastCenterZ;
    }

    public synchronized boolean lastCompleted() {
        return lastCompleted;
    }

    public synchronized void save() throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putLong("seed", seed);
        LongOpenHashSet full = new LongOpenHashSet();
        ListTag partial = new ListTag();
        for (Long2ObjectMap.Entry<long[]> entry : regions.long2ObjectEntrySet()) {
            long[] bits = entry.getValue();
            boolean allFull = true;
            for (long w : bits) {
                if (w != -1L) {
                    allFull = false;
                    break;
                }
            }
            if (allFull) {
                full.add(entry.getLongKey());
            } else {
                CompoundTag reg = new CompoundTag();
                reg.putLong("region", entry.getLongKey());
                reg.put("chunks", new LongArrayTag(bits.clone()));
                partial.add(reg);
            }
        }
        tag.put("full", new LongArrayTag(full.toLongArray()));
        tag.put("partial", partial);
        ListTag earlyList = new ListTag();
        for (Long2ObjectMap.Entry<long[]> entry : early.long2ObjectEntrySet()) {
            CompoundTag reg = new CompoundTag();
            reg.putLong("region", entry.getLongKey());
            reg.put("chunks", new LongArrayTag(entry.getValue().clone()));
            earlyList.add(reg);
        }
        tag.put("early", earlyList);
        if (hasLastRun) {
            CompoundTag last = new CompoundTag();
            last.putInt("size_blocks", lastSizeBlocks);
            last.putInt("center_x", lastCenterX);
            last.putInt("center_z", lastCenterZ);
            last.putBoolean("completed", lastCompleted);
            last.putString("shape", lastShape == ChunkBatchPlan.Shape.CIRCLE ? "circle" : "square");
            last.putBoolean("stopped", lastStopped);
            last.putInt("auto_resumes", autoResumes);
            tag.put("last_run", last);
        }
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(FILE_NAME + ".tmp");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            NbtIo.writeCompressed(tag, out);
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static int bitIndex(int cx, int cz) {
        return ((cx & 31) << 5) | (cz & 31);
    }
}
