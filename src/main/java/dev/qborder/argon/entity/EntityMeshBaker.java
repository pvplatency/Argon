package dev.qborder.argon.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.qborder.argon.mixin.blockentity.access.ModelPartAccessor;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3fc;

public final class EntityMeshBaker {
    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private static final ClassValue<Boolean> STANDARD_RENDER_PATH = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Method method = type.getMethod(
                    "renderToBuffer",
                    PoseStack.class,
                    VertexConsumer.class,
                    int.class,
                    int.class,
                    int.class
                );
                return method.getDeclaringClass() == Model.class;
            } catch (NoSuchMethodException e) {
                return false;
            }
        }
    };

    private EntityMeshBaker() {
    }

    public static boolean supportsModel(Model<?> model) {
        if (model == null) {
            return false;
        }
        return STANDARD_RENDER_PATH.get(model.getClass()) && model.root() != null;
    }

    public static EntityMeshKey computeKey(Model<?> model) {
        if (!supportsModel(model)) {
            return null;
        }
        int[] counters = new int[3];
        long[] hash = new long[]{FNV_OFFSET};
        int maxBones = EntityRenderConfig.maxBonesPerModel;
        if (!walkStructure(model.root(), counters, hash, maxBones)) {
            return null;
        }
        if (counters[2] == 0) {
            return null;
        }
        return new EntityMeshKey(model.getClass().getName(), counters[0], counters[1], counters[2], hash[0]);
    }

    public static EntityMeshData bake(Model<?> model, EntityMeshKey key) {
        if (key == null || !supportsModel(model)) {
            return null;
        }
        int vertexBytesLen = key.vertexCount() * EntityMeshData.VERTEX_STRIDE_BYTES;
        byte[] vertexBytes = new byte[vertexBytesLen];
        ByteBuffer vbuf = ByteBuffer.wrap(vertexBytes).order(ByteOrder.LITTLE_ENDIAN);
        IntArrayList indices = new IntArrayList((key.vertexCount() / 4) * 6);
        int[] boneCursor = new int[1];
        int[] vertexCursor = new int[1];
        long[] structureHash = new long[]{FNV_OFFSET};

        if (!emitPart(model.root(), vbuf, indices, boneCursor, vertexCursor, structureHash, key.boneCount())) {
            return null;
        }
        if (vertexCursor[0] != key.vertexCount() || indices.isEmpty()) {
            return null;
        }
        return new EntityMeshData(key, boneCursor[0], vertexBytes, indices.toIntArray(), structureHash[0]);
    }

    private static boolean walkStructure(ModelPart part, int[] counters, long[] hash, int maxBones) {
        int boneIdx = counters[0]++;
        if (boneIdx >= maxBones) {
            return false;
        }
        ModelPartAccessor accessor = (ModelPartAccessor) (Object) part;
        List<ModelPart.Cube> cubes = accessor.argonBe$getCubes();
        hash[0] = mixInt(hash[0], cubes.size());
        counters[1] += cubes.size();

        for (int i = 0; i < cubes.size(); i++) {
            ModelPart.Cube cube = cubes.get(i);
            ModelPart.Polygon[] polygons = cube.polygons;
            hash[0] = mixInt(hash[0], polygons.length);
            for (int j = 0; j < polygons.length; j++) {
                ModelPart.Polygon poly = polygons[j];
                ModelPart.Vertex[] verts = poly.vertices();
                int vLen = verts.length;
                if (vLen < 3) {
                    continue;
                }
                counters[2] += vLen;
                hash[0] = mixInt(hash[0], vLen);
                Vector3fc normal = poly.normal();
                hash[0] = mixFloat(hash[0], normal.x());
                hash[0] = mixFloat(hash[0], normal.y());
                hash[0] = mixFloat(hash[0], normal.z());
                for (int k = 0; k < vLen; k++) {
                    ModelPart.Vertex v = verts[k];
                    hash[0] = mixFloat(hash[0], v.x());
                    hash[0] = mixFloat(hash[0], v.y());
                    hash[0] = mixFloat(hash[0], v.z());
                    hash[0] = mixFloat(hash[0], v.u());
                    hash[0] = mixFloat(hash[0], v.v());
                }
            }
        }

        Map<String, ModelPart> children = accessor.argonBe$getChildren();
        hash[0] = mixInt(hash[0], children.size());
        for (Map.Entry<String, ModelPart> entry : sortedChildren(children)) {
            hash[0] = mixString(hash[0], entry.getKey());
            if (!walkStructure(entry.getValue(), counters, hash, maxBones)) {
                return false;
            }
        }
        return true;
    }

    private static boolean emitPart(
        ModelPart part,
        ByteBuffer vbuf,
        IntArrayList indices,
        int[] boneCursor,
        int[] vertexCursor,
        long[] structureHash,
        int expectedBones
    ) {
        int boneIdx = boneCursor[0]++;
        if (boneIdx >= expectedBones) {
            return false;
        }
        ModelPartAccessor accessor = (ModelPartAccessor) (Object) part;
        List<ModelPart.Cube> cubes = accessor.argonBe$getCubes();
        structureHash[0] = mixInt(structureHash[0], cubes.size());

        float boneIdxFloat = (float) boneIdx;
        for (int i = 0; i < cubes.size(); i++) {
            ModelPart.Cube cube = cubes.get(i);
            ModelPart.Polygon[] polygons = cube.polygons;
            for (int j = 0; j < polygons.length; j++) {
                ModelPart.Polygon poly = polygons[j];
                ModelPart.Vertex[] verts = poly.vertices();
                int vLen = verts.length;
                if (vLen < 3) {
                    continue;
                }
                Vector3fc normal = poly.normal();
                float nx = normal.x();
                float ny = normal.y();
                float nz = normal.z();

                int baseVertex = vertexCursor[0];
                for (int k = 0; k < vLen; k++) {
                    ModelPart.Vertex v = verts[k];
                    if (vbuf.remaining() < EntityMeshData.VERTEX_STRIDE_BYTES) {
                        return false;
                    }
                    vbuf.putFloat(v.worldX());
                    vbuf.putFloat(v.worldY());
                    vbuf.putFloat(v.worldZ());
                    vbuf.putFloat(nx);
                    vbuf.putFloat(ny);
                    vbuf.putFloat(nz);
                    vbuf.putFloat(v.u());
                    vbuf.putFloat(v.v());
                    vbuf.putFloat(boneIdxFloat);
                    vertexCursor[0]++;
                }

                if (vLen == 4) {
                    indices.add(baseVertex);
                    indices.add(baseVertex + 1);
                    indices.add(baseVertex + 2);
                    indices.add(baseVertex);
                    indices.add(baseVertex + 2);
                    indices.add(baseVertex + 3);
                } else {
                    for (int k = 1; k + 1 < vLen; k++) {
                        indices.add(baseVertex);
                        indices.add(baseVertex + k);
                        indices.add(baseVertex + k + 1);
                    }
                }
            }
        }

        Map<String, ModelPart> children = accessor.argonBe$getChildren();
        structureHash[0] = mixInt(structureHash[0], children.size());
        for (Map.Entry<String, ModelPart> entry : sortedChildren(children)) {
            structureHash[0] = mixString(structureHash[0], entry.getKey());
            if (!emitPart(entry.getValue(), vbuf, indices, boneCursor, vertexCursor, structureHash, expectedBones)) {
                return false;
            }
        }
        return true;
    }

    public static Iterable<Map.Entry<String, ModelPart>> sortedChildren(Map<String, ModelPart> children) {
        if (children.size() <= 1) {
            return children.entrySet();
        }
        return new TreeMap<>(children).entrySet();
    }

    private static long mixInt(long h, int val) {
        h ^= val;
        return h * FNV_PRIME;
    }

    private static long mixFloat(long h, float val) {
        return mixInt(h, Float.floatToRawIntBits(val));
    }

    private static long mixString(long h, String val) {
        for (int i = 0; i < val.length(); i++) {
            h ^= val.charAt(i);
            h *= FNV_PRIME;
        }
        return h;
    }
}
