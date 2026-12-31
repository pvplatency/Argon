package dev.qborder.argon.entity;

import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.cfg.ArgonPaths;
import dev.qborder.argon.mixin.blockentity.access.ModelPartAccessor;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;

public final class EntityMeshCache {
    private static final int MAGIC = 0x41524745;
    private static final int FORMAT_VERSION = 1;

    private static final Map<Model<?>, FlattenedModel> MODEL_LOOKUP = new IdentityHashMap<>();
    private static final Map<EntityMeshKey, EntityMeshData> MESH_BY_KEY = new HashMap<>();
    private static final Map<EntityMeshKey, EntityMeshData> DISK_CACHE = new HashMap<>();
    private static final AtomicBoolean DISK_LOADED = new AtomicBoolean(false);
    private static final AtomicBoolean SAVE_SCHEDULED = new AtomicBoolean(false);
    private static volatile boolean diskDirty = false;
    private static int gpuGeneration = 1;

    private static final ExecutorService IO_THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "argon-entity-cache-io");
        t.setDaemon(true);
        return t;
    });

    public static final class FlattenedModel {
        public static final FlattenedModel UNSUPPORTED = new FlattenedModel(null, null, null);

        public final EntityMeshData mesh;
        public final ModelPart[] parts;
        public final int[] parentIndices;

        FlattenedModel(EntityMeshData mesh, ModelPart[] parts, int[] parentIndices) {
            this.mesh = mesh;
            this.parts = parts;
            this.parentIndices = parentIndices;
        }

        public boolean isUnsupported() {
            return mesh == null;
        }
    }

    private EntityMeshCache() {
    }

    public static int gpuGeneration() {
        return gpuGeneration;
    }

    public static Path cacheFile() {
        String mcVer = SharedConstants.getCurrentVersion().name();
        String safe = mcVer.replaceAll("[^a-zA-Z0-9._-]", "_");
        return ArgonPaths.ROOT.resolve("cache").resolve("entity_meshes-" + safe + ".bin");
    }

    public static void ensureDiskLoaded() {
        if (!EntityRenderConfig.diskCache || !DISK_LOADED.compareAndSet(false, true)) {
            return;
        }
        Path file = cacheFile();
        if (!Files.exists(file)) {
            return;
        }
        IO_THREAD.execute(() -> {
            Map<EntityMeshKey, EntityMeshData> loaded = readDiskCache(file);
            if (!loaded.isEmpty()) {
                synchronized (DISK_CACHE) {
                    DISK_CACHE.putAll(loaded);
                }
                ArgonLog.info("loaded {} cached entity meshes", loaded.size());
            }
        });
    }

    public static FlattenedModel getOrFlatten(Model<?> model) {
        if (model == null) {
            return null;
        }
        FlattenedModel cached = MODEL_LOOKUP.get(model);
        if (cached != null) {
            return cached.isUnsupported() ? null : cached;
        }

        ensureDiskLoaded();

        if (!EntityMeshBaker.supportsModel(model)) {
            MODEL_LOOKUP.put(model, FlattenedModel.UNSUPPORTED);
            return null;
        }

        EntityMeshKey key = EntityMeshBaker.computeKey(model);
        if (key == null) {
            MODEL_LOOKUP.put(model, FlattenedModel.UNSUPPORTED);
            return null;
        }

        EntityMeshData data = MESH_BY_KEY.get(key);
        if (data == null && EntityRenderConfig.diskCache) {
            synchronized (DISK_CACHE) {
                data = DISK_CACHE.remove(key);
            }
            if (data != null) {
                MESH_BY_KEY.put(key, data);
            }
        }

        if (data == null) {
            data = EntityMeshBaker.bake(model, key);
            if (data == null) {
                MODEL_LOOKUP.put(model, FlattenedModel.UNSUPPORTED);
                return null;
            }
            MESH_BY_KEY.put(key, data);
            diskDirty = true;
            if (EntityRenderConfig.diskCache) {
                scheduleSave();
            }
        }

        FlattenedModel flattened = flatten(model, data);
        if (flattened == null) {
            MODEL_LOOKUP.put(model, FlattenedModel.UNSUPPORTED);
            return null;
        }
        MODEL_LOOKUP.put(model, flattened);
        return flattened;
    }

    private static FlattenedModel flatten(Model<?> model, EntityMeshData mesh) {
        ModelPart[] parts = new ModelPart[mesh.boneCount];
        int[] parents = new int[mesh.boneCount];
        int[] cursor = new int[1];
        if (!collectFlat(model.root(), -1, parts, parents, cursor, mesh.boneCount)) {
            return null;
        }
        if (cursor[0] != mesh.boneCount) {
            return null;
        }
        return new FlattenedModel(mesh, parts, parents);
    }

    private static boolean collectFlat(
        ModelPart part,
        int parentIdx,
        ModelPart[] parts,
        int[] parents,
        int[] cursor,
        int expected
    ) {
        int idx = cursor[0]++;
        if (idx >= expected) {
            return false;
        }
        parts[idx] = part;
        parents[idx] = parentIdx;
        ModelPartAccessor accessor = (ModelPartAccessor) (Object) part;
        Map<String, ModelPart> children = accessor.argonBe$getChildren();
        if (!children.isEmpty()) {
            for (Map.Entry<String, ModelPart> entry : EntityMeshBaker.sortedChildren(children)) {
                if (!collectFlat(entry.getValue(), idx, parts, parents, cursor, expected)) {
                    return false;
                }
            }
        }
        return true;
    }

    public static void invalidateMemory() {
        MODEL_LOOKUP.clear();
        for (EntityMeshData data : MESH_BY_KEY.values()) {
            data.resetUpload();
        }
        MESH_BY_KEY.clear();
        synchronized (DISK_CACHE) {
            DISK_CACHE.clear();
        }
        DISK_LOADED.set(false);
        gpuGeneration++;
    }

    public static void clearCache() {
        invalidateMemory();
        diskDirty = false;
        Path file = cacheFile();
        IO_THREAD.execute(() -> {
            try {
                Files.deleteIfExists(file);
                ArgonLog.info("cleared entity mesh cache");
            } catch (IOException e) {
                ArgonLog.warn("failed clearing entity mesh cache ({})", e.getMessage());
            }
        });
    }

    public static void flushDiskSave() {
        if (!EntityRenderConfig.diskCache || !diskDirty) {
            return;
        }
        List<EntityMeshData> snapshot;
        synchronized (MESH_BY_KEY) {
            snapshot = new ArrayList<>(MESH_BY_KEY.values());
        }
        if (snapshot.isEmpty()) {
            return;
        }
        diskDirty = false;
        writeDiskCache(cacheFile(), snapshot);
    }

    private static void scheduleSave() {
        if (!SAVE_SCHEDULED.compareAndSet(false, true)) {
            return;
        }
        List<EntityMeshData> snapshot = new ArrayList<>(MESH_BY_KEY.values());
        Path file = cacheFile();
        IO_THREAD.execute(() -> {
            try {
                Thread.sleep(2000L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            try {
                if (EntityRenderConfig.diskCache && diskDirty) {
                    diskDirty = false;
                    writeDiskCache(file, snapshot);
                }
            } finally {
                SAVE_SCHEDULED.set(false);
            }
        });
    }

    private static Map<EntityMeshKey, EntityMeshData> readDiskCache(Path file) {
        Map<EntityMeshKey, EntityMeshData> result = new HashMap<>();
        String expectedVer = SharedConstants.getCurrentVersion().name();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 65536))) {
            int magic = in.readInt();
            int version = in.readInt();
            if (magic != MAGIC || version != FORMAT_VERSION) {
                return result;
            }
            String fileVer = in.readUTF();
            if (!expectedVer.equals(fileVer)) {
                return result;
            }
            int count = in.readInt();
            if (count < 0 || count > 16384) {
                return result;
            }
            for (int i = 0; i < count; i++) {
                String modelClass = in.readUTF();
                int boneCount = in.readInt();
                int cubeCount = in.readInt();
                int vertexCount = in.readInt();
                long geometryHash = in.readLong();
                long structureHash = in.readLong();
                int vertexByteLen = in.readInt();
                int indexLen = in.readInt();

                if (boneCount <= 0 || vertexCount <= 0 || vertexByteLen != vertexCount * EntityMeshData.VERTEX_STRIDE_BYTES || indexLen <= 0) {
                    return new HashMap<>();
                }
                byte[] vertexBytes = new byte[vertexByteLen];
                in.readFully(vertexBytes);
                int[] indices = new int[indexLen];
                for (int j = 0; j < indexLen; j++) {
                    indices[j] = in.readInt();
                }

                EntityMeshKey key = new EntityMeshKey(modelClass, boneCount, cubeCount, vertexCount, geometryHash);
                result.put(key, new EntityMeshData(key, boneCount, vertexBytes, indices, structureHash));
            }
        } catch (IOException e) {
            ArgonLog.warn("failed reading entity mesh cache ({})", e.getMessage());
            return new HashMap<>();
        }
        return result;
    }

    private static void writeDiskCache(Path file, List<EntityMeshData> entries) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp), 65536))) {
                out.writeInt(MAGIC);
                out.writeInt(FORMAT_VERSION);
                out.writeUTF(SharedConstants.getCurrentVersion().name());
                out.writeInt(entries.size());
                for (EntityMeshData entry : entries) {
                    out.writeUTF(entry.key.modelClass());
                    out.writeInt(entry.boneCount);
                    out.writeInt(entry.key.cubeCount());
                    out.writeInt(entry.vertexCount);
                    out.writeLong(entry.key.geometryHash());
                    out.writeLong(entry.structureHash);
                    out.writeInt(entry.vertexBytes.length);
                    out.writeInt(entry.indices.length);
                    out.write(entry.vertexBytes);
                    for (int idx : entry.indices) {
                        out.writeInt(idx);
                    }
                }
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ignored) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            ArgonLog.warn("failed writing entity mesh cache ({})", e.getMessage());
        }
    }
}
