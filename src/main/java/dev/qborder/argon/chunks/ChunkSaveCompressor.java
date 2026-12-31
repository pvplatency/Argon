package dev.qborder.argon.chunks;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jspecify.annotations.Nullable;

public final class ChunkSaveCompressor {
    private static final AtomicInteger THREAD_ID = new AtomicInteger();
    private static final int THREADS = Math.clamp(Runtime.getRuntime().availableProcessors() - 2, 1, 8);
    private static final ForkJoinPool POOL = new ForkJoinPool(THREADS, pool -> {
        ForkJoinWorkerThread t = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
        t.setName("argon-save-" + THREAD_ID.getAndIncrement());
        t.setDaemon(true);
        return t;
    }, null, true);

    private static final Map<CompoundTag, byte[]> COMPRESSED = Collections.synchronizedMap(new IdentityHashMap<>());

    private ChunkSaveCompressor() {
    }

    public static void queue(CompoundTag tag, CompletableFuture<?> stored) {
        if (THREADS <= 1 || tag == null || stored.isDone()) {
            return;
        }
        POOL.execute(() -> {
            if (stored.isDone()) {
                return;
            }
            byte[] encoded = encode(tag);
            if (encoded == null) {
                return;
            }
            COMPRESSED.put(tag, encoded);
            stored.whenComplete((ignored, err) -> COMPRESSED.remove(tag));
        });
    }

    public static @Nullable ByteBuffer take(CompoundTag tag, RegionFileVersion version) {
        byte[] bytes = COMPRESSED.remove(tag);
        if (bytes == null || bytes[4] != (byte) version.getId()) {
            return null;
        }
        return ByteBuffer.wrap(bytes);
    }

    private static @Nullable byte[] encode(CompoundTag tag) {
        try {
            RegionFileVersion ver = RegionFileVersion.getSelected();
            ByteArrayOutputStream buf = new ByteArrayOutputStream(8192);
            buf.write(new byte[]{0, 0, 0, 0, (byte) ver.getId()});
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(ver.wrap(buf)))) {
                NbtIo.write(tag, (DataOutput) out);
            }
            byte[] bytes = buf.toByteArray();
            ByteBuffer.wrap(bytes).putInt(0, bytes.length - 5 + 1);
            return bytes;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }
}
