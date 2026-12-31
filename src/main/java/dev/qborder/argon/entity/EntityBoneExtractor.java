package dev.qborder.argon.entity;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

public final class EntityBoneExtractor {
    private static final float INV_SCALE = 1.0F / 16.0F;

    private Matrix4f[] boneMats;
    private boolean[] hiddenFlags;
    private final Matrix4f combined = new Matrix4f();

    public EntityBoneExtractor(int initialBones) {
        int size = Math.max(32, initialBones);
        this.boneMats = new Matrix4f[size];
        this.hiddenFlags = new boolean[size];
        for (int i = 0; i < size; i++) {
            this.boneMats[i] = new Matrix4f();
        }
    }

    private void ensureCapacity(int count) {
        if (count <= boneMats.length) {
            return;
        }
        int next = Math.max(count, boneMats.length * 2);
        Matrix4f[] nextMats = new Matrix4f[next];
        System.arraycopy(boneMats, 0, nextMats, 0, boneMats.length);
        for (int i = boneMats.length; i < next; i++) {
            nextMats[i] = new Matrix4f();
        }
        boneMats = nextMats;
        hiddenFlags = new boolean[next];
    }

    public <S> void extractAffineToAddress(
        EntityMeshCache.FlattenedModel flattened,
        Model<? super S> model,
        S state,
        Matrix4f poseMat,
        long baseAddress
    ) {
        model.setupAnim(state);

        ModelPart[] parts = flattened.parts;
        int[] parents = flattened.parentIndices;
        int count = parts.length;
        ensureCapacity(count);

        Matrix4f[] mats = this.boneMats;
        boolean[] hidden = this.hiddenFlags;
        Matrix4f out = this.combined;
        long addr = baseAddress;

        for (int i = 0; i < count; i++) {
            ModelPart part = parts[i];
            int parent = parents[i];
            boolean isHidden = (parent >= 0 && hidden[parent]) || !part.visible || part.skipDraw;
            hidden[i] = isHidden;

            if (isHidden) {
                MemoryUtil.memSet(addr, 0, 48L);
            } else {
                Matrix4f mat = mats[i];
                if (parent >= 0) {
                    mat.set(mats[parent]);
                } else {
                    mat.identity();
                }

                float px = part.x;
                float py = part.y;
                float pz = part.z;
                if (px != 0.0F || py != 0.0F || pz != 0.0F) {
                    mat.translate(px * INV_SCALE, py * INV_SCALE, pz * INV_SCALE);
                }

                float rx = part.xRot;
                float ry = part.yRot;
                float rz = part.zRot;
                if (rx != 0.0F || ry != 0.0F || rz != 0.0F) {
                    if (rz != 0.0F && ry == 0.0F && rx == 0.0F) {
                        mat.rotateZ(rz);
                    } else if (ry != 0.0F && rz == 0.0F && rx == 0.0F) {
                        mat.rotateY(ry);
                    } else if (rx != 0.0F && rz == 0.0F && ry == 0.0F) {
                        mat.rotateX(rx);
                    } else {
                        mat.rotateZYX(rz, ry, rx);
                    }
                }

                float sx = part.xScale;
                float sy = part.yScale;
                float sz = part.zScale;
                if (sx != 1.0F || sy != 1.0F || sz != 1.0F) {
                    mat.scale(sx, sy, sz);
                }

                poseMat.mulAffine(mat, out);
                MemoryUtil.memPutFloat(addr, out.m00());
                MemoryUtil.memPutFloat(addr + 4L, out.m10());
                MemoryUtil.memPutFloat(addr + 8L, out.m20());
                MemoryUtil.memPutFloat(addr + 12L, out.m30());

                MemoryUtil.memPutFloat(addr + 16L, out.m01());
                MemoryUtil.memPutFloat(addr + 20L, out.m11());
                MemoryUtil.memPutFloat(addr + 24L, out.m21());
                MemoryUtil.memPutFloat(addr + 28L, out.m31());

                MemoryUtil.memPutFloat(addr + 32L, out.m02());
                MemoryUtil.memPutFloat(addr + 36L, out.m12());
                MemoryUtil.memPutFloat(addr + 40L, out.m22());
                MemoryUtil.memPutFloat(addr + 44L, out.m32());
            }
            addr += 48L;
        }
    }
}
