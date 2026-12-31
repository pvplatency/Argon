package dev.qborder.argon.entity;

//? if =26.2 {
/*import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
*///?} else {
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.IndexType;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.cfg.ArgonLog;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

public final class EntityBatchBuffer implements AutoCloseable {
    public static final int UBO_VEC4_CAPACITY = 4096;
    public static final int UBO_HEADER_VEC4S = 1;
    public static final int UBO_DATA_VEC4S = UBO_VEC4_CAPACITY - UBO_HEADER_VEC4S;
    public static final int UBO_BYTES = UBO_VEC4_CAPACITY * 16;
    public static final int BONE_BYTES = 48;
    public static final int META_BYTES = 16;

    private static final int INITIAL_MESH_VERTICES = 16384;
    private static final int INITIAL_MESH_INDICES = 32768;
    private static final int INITIAL_CHUNKS = 8;
    //? if =26.2 {
    /*private static final int RING_SIZE = 3;
    private final GpuBuffer[] uboRing = new GpuBuffer[RING_SIZE];
    private final int[] uboRingChunks = new int[RING_SIZE];
    private int ringIndex = 0;
    *///?}

    private GpuBuffer meshVertexBuffer;
    private GpuBuffer meshIndexBuffer;
    private int meshVertexCap = INITIAL_MESH_VERTICES;
    private int meshIndexCap = INITIAL_MESH_INDICES;
    private int meshVertexUsed = 0;
    private int meshIndexUsed = 0;
    private int meshGeneration = -1;
    private boolean meshNeedsRebuild = false;
    private int meshUploadedVerts = 0;
    private int meshUploadedIndices = 0;

    private byte[] cpuVertexData = new byte[INITIAL_MESH_VERTICES * EntityMeshData.VERTEX_STRIDE_BYTES];
    private int[] cpuIndexData = new int[INITIAL_MESH_INDICES];

    private ByteBuffer[] chunkBuffers = new ByteBuffer[INITIAL_CHUNKS];
    private long[] chunkAddresses = new long[INITIAL_CHUNKS];
    private int[] chunkUsedBytes = new int[INITIAL_CHUNKS];
    private GpuBufferSlice[] chunkSlices = new GpuBufferSlice[INITIAL_CHUNKS];
    private int chunkCount = 0;
    private int uploadedChunkCount = 0;
    private boolean uploadedThisFrame = false;

    private ByteBuffer meshScratch;

    public EntityBatchBuffer() {
        for (int i = 0; i < INITIAL_CHUNKS; i++) {
            allocateChunkSlot(i);
        }
    }

    private void allocateChunkSlot(int idx) {
        ByteBuffer buf = MemoryUtil.memAlloc(UBO_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        chunkBuffers[idx] = buf;
        chunkAddresses[idx] = MemoryUtil.memAddress(buf);
        chunkUsedBytes[idx] = 0;
    }

    private void ensureChunkCapacity(int needed) {
        if (needed <= chunkBuffers.length) {
            return;
        }
        int prev = chunkBuffers.length;
        int next = Math.max(needed, prev * 2);
        chunkBuffers = Arrays.copyOf(chunkBuffers, next);
        chunkAddresses = Arrays.copyOf(chunkAddresses, next);
        chunkUsedBytes = Arrays.copyOf(chunkUsedBytes, next);
        chunkSlices = Arrays.copyOf(chunkSlices, next);
        for (int i = prev; i < next; i++) {
            allocateChunkSlot(i);
        }
    }

    public static int maxInstancesForBones(int boneCount) {
        int strideVec4s = 1 + boneCount * 3;
        return Math.max(0, UBO_DATA_VEC4S / strideVec4s);
    }

    public void beginFrame(int generation) {
        if (generation != meshGeneration) {
            meshVertexUsed = 0;
            meshIndexUsed = 0;
            meshUploadedVerts = 0;
            meshUploadedIndices = 0;
            meshNeedsRebuild = true;
            meshGeneration = generation;
        }
        if (chunkCount > 0) {
            Arrays.fill(chunkSlices, 0, chunkCount, null);
        }
        chunkCount = 0;
        uploadedChunkCount = 0;
        uploadedThisFrame = false;
    }

    public void resetFrame() {
        if (chunkCount > 0) {
            Arrays.fill(chunkSlices, 0, chunkCount, null);
        }
        chunkCount = 0;
        uploadedChunkCount = 0;
        uploadedThisFrame = false;
    }

    public int chunkCount() {
        return chunkCount;
    }

    public int beginChunk(int boneCount) {
        int idx = chunkCount;
        ensureChunkCapacity(idx + 1);
        long addr = chunkAddresses[idx];
        int strideVec4s = 1 + boneCount * 3;
        MemoryUtil.memPutInt(addr, boneCount);
        MemoryUtil.memPutInt(addr + 4L, strideVec4s);
        MemoryUtil.memPutInt(addr + 8L, 0);
        MemoryUtil.memPutInt(addr + 12L, 0);
        chunkUsedBytes[idx] = 16;
        chunkCount = idx + 1;
        return idx;
    }

    public long writeInstanceHeader(int chunkIdx, int instanceInChunk, int boneCount, int argb, int packedLight, int packedOverlay) {
        int strideBytes = (1 + boneCount * 3) * 16;
        long metaAddr = chunkAddresses[chunkIdx] + 16L + (long) instanceInChunk * strideBytes;

        MemoryUtil.memPutFloat(metaAddr, (float) (argb & 0xFFFFFF));
        MemoryUtil.memPutFloat(metaAddr + 4L, (float) ((argb >>> 24) & 0xFF));
        int lightKey = (packedLight & 0x3FF) | (((packedLight >>> 16) & 0x3FF) << 10);
        int overlayKey = (packedOverlay & 0x3FF) | (((packedOverlay >>> 16) & 0x3FF) << 10);
        MemoryUtil.memPutFloat(metaAddr + 8L, (float) lightKey);
        MemoryUtil.memPutFloat(metaAddr + 12L, (float) overlayKey);

        int end = 16 + (instanceInChunk + 1) * strideBytes;
        if (end > chunkUsedBytes[chunkIdx]) {
            chunkUsedBytes[chunkIdx] = end;
        }
        return metaAddr + META_BYTES;
    }

    public boolean stageMesh(EntityMeshData mesh) {
        if (mesh.isUploaded(meshGeneration)) {
            return true;
        }
        int neededVerts = meshVertexUsed + mesh.vertexCount;
        int neededIndices = meshIndexUsed + mesh.indexCount;
        if (neededVerts > meshVertexCap) {
            while (meshVertexCap < neededVerts) {
                meshVertexCap *= 2;
            }
            cpuVertexData = Arrays.copyOf(cpuVertexData, meshVertexCap * EntityMeshData.VERTEX_STRIDE_BYTES);
            meshNeedsRebuild = true;
        }
        if (neededIndices > meshIndexCap) {
            while (meshIndexCap < neededIndices) {
                meshIndexCap *= 2;
            }
            cpuIndexData = Arrays.copyOf(cpuIndexData, meshIndexCap);
            meshNeedsRebuild = true;
        }

        int firstVertex = meshVertexUsed;
        int firstIndex = meshIndexUsed;
        System.arraycopy(
            mesh.vertexBytes,
            0,
            cpuVertexData,
            firstVertex * EntityMeshData.VERTEX_STRIDE_BYTES,
            mesh.vertexBytes.length
        );
        System.arraycopy(mesh.indices, 0, cpuIndexData, firstIndex, mesh.indexCount);

        meshVertexUsed = neededVerts;
        meshIndexUsed = neededIndices;
        mesh.markUploaded(firstVertex, firstIndex, meshGeneration);
        return true;
    }

    public void finishPrepare() {
        if (uploadedThisFrame && uploadedChunkCount >= chunkCount) {
            return;
        }
        flushPendingMeshes();
        if (chunkCount == 0) {
            return;
        }

        //? if =26.2 {
        /*int start = uploadedThisFrame ? uploadedChunkCount : 0;
        if (!uploadedThisFrame) {
            ringIndex = (ringIndex + 1) % RING_SIZE;
        }
        GpuDevice device = RenderSystem.getDevice();
        if (uboRing[ringIndex] == null || uboRingChunks[ringIndex] < chunkCount) {
            if (uboRing[ringIndex] != null) {
                uboRing[ringIndex].close();
            }
            int nextCap = Math.max(chunkCount, Math.max(INITIAL_CHUNKS, uboRingChunks[ringIndex] * 2));
            uboRingChunks[ringIndex] = nextCap;
            uboRing[ringIndex] = device.createBuffer(
                () -> "Argon Entity UBO " + ringIndex,
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                (long) nextCap * UBO_BYTES
            );
            start = 0;
        }
        GpuBuffer ringBuf = uboRing[ringIndex];
        CommandEncoder encoder = device.createCommandEncoder();
        for (int i = start; i < chunkCount; i++) {
            int used = chunkUsedBytes[i];
            ByteBuffer src = chunkBuffers[i];
            src.position(0).limit(used);
            long offset = (long) i * UBO_BYTES;
            encoder.writeToBuffer(ringBuf.slice(offset, used), src);
            chunkSlices[i] = ringBuf.slice(offset, UBO_BYTES);
        }
        *///?} else {
        int start = uploadedThisFrame ? uploadedChunkCount : 0;
        var device = RenderSystem.getDevice();
        int align = Math.max(256, device.getDeviceInfo().limits().minUniformOffsetAlignment());
        var transientMem = device.createCommandEncoder().transientMemory();
        for (int i = start; i < chunkCount; i++) {
            int used = chunkUsedBytes[i];
            long dstAlign = align;
            GpuBufferSlice.MappedView view = transientMem.allocateGpuMapped(
                UBO_BYTES,
                dstAlign,
                GpuBuffer.USAGE_UNIFORM
            );
            try {
                long dstPtr = MemoryUtil.memAddress(view.data());
                MemoryUtil.memCopy(chunkAddresses[i], dstPtr, used);
                chunkSlices[i] = view.slice();
            } finally {
                view.close();
            }
        }
        //?}
        uploadedChunkCount = chunkCount;
        uploadedThisFrame = true;
    }

    private void flushPendingMeshes() {
        if (meshVertexUsed == 0 || meshIndexUsed == 0) {
            return;
        }
        if (meshVertexBuffer == null || meshIndexBuffer == null || meshNeedsRebuild) {
            rebuildMeshBuffers();
            meshNeedsRebuild = false;
            meshUploadedVerts = meshVertexUsed;
            meshUploadedIndices = meshIndexUsed;
            return;
        }
        if (meshVertexUsed == meshUploadedVerts && meshIndexUsed == meshUploadedIndices) {
            return;
        }
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        int vStart = meshUploadedVerts;
        int vCount = meshVertexUsed - vStart;
        if (vCount > 0) {
            long vOff = (long) vStart * EntityMeshData.VERTEX_STRIDE_BYTES;
            int vLen = vCount * EntityMeshData.VERTEX_STRIDE_BYTES;
            ByteBuffer vb = ensureMeshScratch(vLen);
            vb.put(cpuVertexData, (int) vOff, vLen).flip();
            encoder.writeToBuffer(meshVertexBuffer.slice(vOff, vLen), vb);
        }
        int iStart = meshUploadedIndices;
        int iCount = meshIndexUsed - iStart;
        if (iCount > 0) {
            long iOff = (long) iStart * 4L;
            int iLen = iCount * 4;
            ByteBuffer ib = ensureMeshScratch(iLen);
            for (int i = iStart; i < meshIndexUsed; i++) {
                ib.putInt(cpuIndexData[i]);
            }
            ib.flip();
            encoder.writeToBuffer(meshIndexBuffer.slice(iOff, iLen), ib);
        }
        meshUploadedVerts = meshVertexUsed;
        meshUploadedIndices = meshIndexUsed;
    }

    private void rebuildMeshBuffers() {
        closeMeshBuffers();
        int vBytes = meshVertexCap * EntityMeshData.VERTEX_STRIDE_BYTES;
        int iBytes = meshIndexCap * 4;
        try {
            //? if =26.2 {
            /*GpuDevice device = RenderSystem.getDevice();
            meshVertexBuffer = device.createBuffer(() -> "Argon Entity Mesh VB", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, vBytes);
            meshIndexBuffer = device.createBuffer(() -> "Argon Entity Mesh IB", GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, iBytes);
            *///?} else {
            var device = RenderSystem.getDevice();
            meshVertexBuffer = device.createBuffer(() -> "Argon Entity Mesh VB", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, vBytes);
            meshIndexBuffer = device.createBuffer(() -> "Argon Entity Mesh IB", GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, iBytes);
            //?}
            CommandEncoder encoder = device.createCommandEncoder();
            if (meshVertexUsed > 0) {
                int usedVBytes = meshVertexUsed * EntityMeshData.VERTEX_STRIDE_BYTES;
                ByteBuffer vb = ensureMeshScratch(usedVBytes);
                vb.put(cpuVertexData, 0, usedVBytes).flip();
                encoder.writeToBuffer(meshVertexBuffer.slice(0L, usedVBytes), vb);
            }
            if (meshIndexUsed > 0) {
                int usedIBytes = meshIndexUsed * 4;
                ByteBuffer ib = ensureMeshScratch(usedIBytes);
                for (int i = 0; i < meshIndexUsed; i++) {
                    ib.putInt(cpuIndexData[i]);
                }
                ib.flip();
                encoder.writeToBuffer(meshIndexBuffer.slice(0L, usedIBytes), ib);
            }
        } catch (Throwable t) {
            ArgonLog.warn("entity mesh buffer alloc failed ({})", t.getMessage());
            closeMeshBuffers();
        }
    }

    public GpuBufferSlice chunkSlice(int chunkIdx) {
        return chunkSlices[chunkIdx];
    }

    public boolean isReady() {
        return uploadedThisFrame && meshVertexBuffer != null && meshIndexBuffer != null;
    }

    public GpuBuffer meshVertexBuffer() {
        return meshVertexBuffer;
    }

    public GpuBuffer meshIndexBuffer() {
        return meshIndexBuffer;
    }

    public IndexType indexType() {
        return IndexType.INT;
    }

    private ByteBuffer ensureMeshScratch(int bytes) {
        if (meshScratch == null || meshScratch.capacity() < bytes) {
            if (meshScratch != null) {
                MemoryUtil.memFree(meshScratch);
            }
            meshScratch = MemoryUtil.memAlloc(Math.max(bytes, 65536)).order(ByteOrder.LITTLE_ENDIAN);
        }
        meshScratch.clear();
        return meshScratch;
    }

    private void closeMeshBuffers() {
        if (meshVertexBuffer != null) {
            meshVertexBuffer.close();
            meshVertexBuffer = null;
        }
        if (meshIndexBuffer != null) {
            meshIndexBuffer.close();
            meshIndexBuffer = null;
        }
    }

    @Override
    public void close() {
        closeMeshBuffers();
        //? if =26.2 {
        /*for (int i = 0; i < RING_SIZE; i++) {
            if (uboRing[i] != null) {
                uboRing[i].close();
                uboRing[i] = null;
            }
            uboRingChunks[i] = 0;
        }
        *///?}
        for (int i = 0; i < chunkBuffers.length; i++) {
            if (chunkBuffers[i] != null) {
                MemoryUtil.memFree(chunkBuffers[i]);
                chunkBuffers[i] = null;
                chunkAddresses[i] = 0L;
                chunkUsedBytes[i] = 0;
            }
            chunkSlices[i] = null;
        }
        if (meshScratch != null) {
            MemoryUtil.memFree(meshScratch);
            meshScratch = null;
        }
        chunkCount = 0;
        uploadedChunkCount = 0;
        uploadedThisFrame = false;
        meshGeneration = -1;
        meshVertexUsed = 0;
        meshIndexUsed = 0;
        meshUploadedVerts = 0;
        meshUploadedIndices = 0;
        meshNeedsRebuild = false;
    }
}
