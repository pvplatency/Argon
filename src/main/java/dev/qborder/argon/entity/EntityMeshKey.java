package dev.qborder.argon.entity;

import java.util.Objects;

public final class EntityMeshKey {
    private final String modelClass;
    private final int boneCount;
    private final int cubeCount;
    private final int vertexCount;
    private final long geometryHash;
    private final int hashCode;

    public EntityMeshKey(String modelClass, int boneCount, int cubeCount, int vertexCount, long geometryHash) {
        this.modelClass = modelClass;
        this.boneCount = boneCount;
        this.cubeCount = cubeCount;
        this.vertexCount = vertexCount;
        this.geometryHash = geometryHash;
        this.hashCode = computeHash(modelClass, boneCount, cubeCount, vertexCount, geometryHash);
    }

    private static int computeHash(String modelClass, int boneCount, int cubeCount, int vertexCount, long geometryHash) {
        int h = modelClass.hashCode();
        h = 31 * h + boneCount;
        h = 31 * h + cubeCount;
        h = 31 * h + vertexCount;
        h = 31 * h + Long.hashCode(geometryHash);
        return h;
    }

    public String modelClass() {
        return modelClass;
    }

    public int boneCount() {
        return boneCount;
    }

    public int cubeCount() {
        return cubeCount;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public long geometryHash() {
        return geometryHash;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EntityMeshKey other)) {
            return false;
        }
        return boneCount == other.boneCount
            && cubeCount == other.cubeCount
            && vertexCount == other.vertexCount
            && geometryHash == other.geometryHash
            && Objects.equals(modelClass, other.modelClass);
    }

    @Override
    public int hashCode() {
        return hashCode;
    }
}
