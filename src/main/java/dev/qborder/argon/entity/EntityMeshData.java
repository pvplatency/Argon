package dev.qborder.argon.entity;

public final class EntityMeshData {
    public static final int VERTEX_STRIDE_BYTES = 36;
    public static final int VERTEX_STRIDE_FLOATS = 9;

    public final EntityMeshKey key;
    public final int boneCount;
    public final int vertexCount;
    public final int indexCount;
    public final byte[] vertexBytes;
    public final int[] indices;
    public final long structureHash;

    public int firstVertex = -1;
    public int firstIndex = -1;
    public int uploadGeneration = -1;

    public EntityMeshData(EntityMeshKey key, int boneCount, byte[] vertexBytes, int[] indices, long structureHash) {
        this.key = key;
        this.boneCount = boneCount;
        this.vertexBytes = vertexBytes;
        this.indices = indices;
        this.vertexCount = vertexBytes.length / VERTEX_STRIDE_BYTES;
        this.indexCount = indices.length;
        this.structureHash = structureHash;
    }

    public boolean isUploaded(int generation) {
        return firstVertex >= 0 && firstIndex >= 0 && uploadGeneration == generation;
    }

    public void markUploaded(int firstVertex, int firstIndex, int generation) {
        this.firstVertex = firstVertex;
        this.firstIndex = firstIndex;
        this.uploadGeneration = generation;
    }

    public void resetUpload() {
        this.firstVertex = -1;
        this.firstIndex = -1;
        this.uploadGeneration = -1;
    }
}
