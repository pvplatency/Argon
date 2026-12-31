package dev.qborder.argon.pack;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ZipPackCache {
    private static final int MAX_CACHED_FILE_BYTES = 256 * 1024;
    private static final long MAX_CACHE_TOTAL_BYTES = 32L * 1024 * 1024;
    private static final int EXTRA_COPY_COUNT = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 4);
    private static final int HOT_READ_THRESHOLD = 64;

    private static final AtomicLong RESERVED_BYTES = new AtomicLong();
    private static final Map<ZipFile, Map<String, byte[]>> META_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ZipFile, ArchiveCopies> ZIP_COPIES = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_SLOT = new AtomicInteger();
    private static final ThreadLocal<Integer> THREAD_SLOT = ThreadLocal.withInitial(() -> NEXT_SLOT.getAndIncrement() % (EXTRA_COPY_COUNT + 1));

    private static volatile boolean cacheActive;

    private ZipPackCache() {
    }

    public static void beginReload() {
        clearMetadata();
        cacheActive = true;
    }

    public static void endReload() {
        cacheActive = false;
        clearMetadata();
    }

    public static void clearMetadata() {
        synchronized (META_CACHE) {
            META_CACHE.clear();
            RESERVED_BYTES.set(0);
        }
    }

    public static boolean isCacheActive() {
        return cacheActive && PackConfig.isZipIndexActive();
    }

    public static InputStream open(ZipFile zip, ZipEntry entry) throws IOException {
        if (!PackConfig.isZipIndexActive()) {
            return zip.getInputStream(entry);
        }
        String name = entry.getName();
        long size = entry.getSize();
        if (!cacheActive || size < 0 || size > MAX_CACHED_FILE_BYTES || !isMetadataFile(name)) {
            return openParallel(zip, entry);
        }

        Map<String, byte[]> files;
        synchronized (META_CACHE) {
            files = META_CACHE.computeIfAbsent(zip, unused -> new ConcurrentHashMap<>());
        }
        byte[] cached = files.get(name);
        if (cached != null) {
            zip.size();
            return new ByteArrayInputStream(cached);
        }

        long charge = size + 128L + name.length() * 2L;
        if (RESERVED_BYTES.addAndGet(charge) > MAX_CACHE_TOTAL_BYTES) {
            RESERVED_BYTES.addAndGet(-charge);
            return openParallel(zip, entry);
        }

        byte[] data = new byte[(int) size];
        boolean exact;
        try (InputStream in = openParallel(zip, entry)) {
            exact = in.readNBytes(data, 0, data.length) == data.length && in.read() < 0;
        } catch (IOException | RuntimeException e) {
            RESERVED_BYTES.addAndGet(-charge);
            throw e;
        }

        if (!exact) {
            RESERVED_BYTES.addAndGet(-charge);
            return openParallel(zip, entry);
        }
        if (files.putIfAbsent(name, data) != null) {
            RESERVED_BYTES.addAndGet(-charge);
        }
        return new ByteArrayInputStream(data);
    }

    public static InputStream openParallel(ZipFile zip, ZipEntry entry) throws IOException {
        ArchiveCopies archive = ZIP_COPIES.computeIfAbsent(zip, ArchiveCopies::new);
        FileSystem copy = archive.copyForSlot(THREAD_SLOT.get());
        if (copy != null && !entry.isDirectory()) {
            try {
                Path path = copy.getPath("/" + entry.getName());
                if (Files.size(path) == entry.getSize()) {
                    return Files.newInputStream(path);
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }
        return zip.getInputStream(entry);
    }

    public static void onClose(ZipFile zip) {
        if (zip == null) {
            return;
        }
        synchronized (META_CACHE) {
            META_CACHE.remove(zip);
        }
        ArchiveCopies archive = ZIP_COPIES.remove(zip);
        if (archive != null) {
            archive.closed = true;
            Thread.ofVirtual().name("argon-zip-close").start(archive::closeAll);
        }
    }

    private static boolean isMetadataFile(String name) {
        return name.endsWith(".json")
            || name.endsWith(".mcmeta")
            || name.endsWith(".jem")
            || name.endsWith(".jpm")
            || name.endsWith(".properties");
    }

    private static final class ArchiveCopies {
        private final ZipFile zip;
        private final AtomicInteger reads = new AtomicInteger();
        private volatile FileSystem[] copies;
        private volatile boolean closed;

        private ArchiveCopies(ZipFile zip) {
            this.zip = zip;
        }

        private FileSystem copyForSlot(int slot) {
            FileSystem[] ready = this.copies;
            if (ready == null) {
                if (this.reads.incrementAndGet() == HOT_READ_THRESHOLD) {
                    Thread.ofPlatform().name("argon-zip-copies").daemon().start(this::openAll);
                }
                return null;
            }
            if (slot == 0 || slot > ready.length || this.closed) {
                return null;
            }
            return ready[slot - 1];
        }

        private void openAll() {
            FileSystem[] opened = openCopies(Path.of(this.zip.getName()));
            this.copies = opened;
            try {
                this.zip.size();
            } catch (IllegalStateException ignored) {
                ZIP_COPIES.remove(this.zip, this);
                this.closed = true;
            }
            if (this.closed) {
                closeAll();
            }
        }

        private void closeAll() {
            FileSystem[] opened = this.copies;
            if (opened == null) {
                return;
            }
            for (FileSystem fs : opened) {
                try {
                    fs.close();
                } catch (IOException | RuntimeException ignored) {
                }
            }
        }

        private static FileSystem[] openCopies(Path path) {
            FileSystem[] systems = new FileSystem[EXTRA_COPY_COUNT];
            int count = 0;
            try {
                for (; count < EXTRA_COPY_COUNT; count++) {
                    systems[count] = FileSystems.newFileSystem(path, Map.of());
                }
                return systems;
            } catch (IOException | RuntimeException ignored) {
                for (int i = 0; i < count; i++) {
                    try {
                        systems[i].close();
                    } catch (IOException | RuntimeException closeIgnored) {
                    }
                }
                return new FileSystem[0];
            }
        }
    }
}
