package dev.qborder.argon.mixin.entity;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.entity.EntityRenderConfig;
import dev.qborder.argon.entity.EntityShadowCache;
import java.util.List;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.ShadowFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShadowFeatureRenderer.class)
public abstract class ShadowFeatureRendererMixin extends RenderTypeFeatureRenderer<ShadowFeatureRenderer.Submit> {
    @Shadow
    @Final
    private static RenderType SHADOW_RENDER_TYPE;

    @Inject(method = "buildGroup", at = @At("HEAD"), cancellable = true)
    private void argon$fastShadowBuildGroup(
        FeatureFrameContext context,
        List<ShadowFeatureRenderer.Submit> submits,
        CallbackInfo ci
    ) {
        int sLen = submits.size();
        if (sLen == 0) {
            this.getVertexBuilder(SHADOW_RENDER_TYPE);
            ci.cancel();
            return;
        }
        boolean dev = ArgonLog.isDevEnabled() && EntityRenderConfig.isActive();
        long t0 = dev ? System.nanoTime() : 0L;
        int pieceCount = 0;

        VertexConsumer builder = this.getVertexBuilder(SHADOW_RENDER_TYPE);

        for (int s = 0; s < sLen; s++) {
            ShadowFeatureRenderer.Submit submit = submits.get(s);
            List<EntityRenderState.ShadowPiece> pieces = submit.pieces();
            int pLen = pieces.size();
            if (pLen == 0) {
                continue;
            }
            Matrix4fc m = submit.pose();
            float m00 = m.m00();
            float m10 = m.m10();
            float m20 = m.m20();
            float m30 = m.m30();
            float m01 = m.m01();
            float m11 = m.m11();
            float m21 = m.m21();
            float m31 = m.m31();
            float m02 = m.m02();
            float m12 = m.m12();
            float m22 = m.m22();
            float m32 = m.m32();
            float invDoubleRadius = -0.5F / submit.radius();

            for (int p = 0; p < pLen; p++) {
                EntityRenderState.ShadowPiece piece = pieces.get(p);
                float alpha = piece.alpha();
                if (alpha <= 0.002F) {
                    continue;
                }
                AABB aabb = piece.shapeBelow().bounds();
                float relX = piece.relativeX();
                float relY = piece.relativeY();
                float relZ = piece.relativeZ();
                float x0 = relX + (float) aabb.minX;
                float x1 = relX + (float) aabb.maxX;
                float y0 = relY + (float) aabb.minY;
                float z0 = relZ + (float) aabb.minZ;
                float z1 = relZ + (float) aabb.maxZ;
                float u0 = x0 * invDoubleRadius + 0.5F;
                float u1 = x1 * invDoubleRadius + 0.5F;
                float v0 = z0 * invDoubleRadius + 0.5F;
                float v1 = z1 * invDoubleRadius + 0.5F;
                int color = ARGB.white(alpha);

                float yx = m10 * y0 + m30;
                float yy = m11 * y0 + m31;
                float yz = m12 * y0 + m32;

                float x0m0 = m00 * x0 + yx;
                float x0m1 = m01 * x0 + yy;
                float x0m2 = m02 * x0 + yz;
                float x1m0 = m00 * x1 + yx;
                float x1m1 = m01 * x1 + yy;
                float x1m2 = m02 * x1 + yz;

                float z0m0 = m20 * z0;
                float z0m1 = m21 * z0;
                float z0m2 = m22 * z0;
                float z1m0 = m20 * z1;
                float z1m1 = m21 * z1;
                float z1m2 = m22 * z1;

                builder.addVertex(x0m0 + z0m0, x0m1 + z0m1, x0m2 + z0m2, color, u0, v0, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
                builder.addVertex(x0m0 + z1m0, x0m1 + z1m1, x0m2 + z1m2, color, u0, v1, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
                builder.addVertex(x1m0 + z1m0, x1m1 + z1m1, x1m2 + z1m2, color, u1, v1, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
                builder.addVertex(x1m0 + z0m0, x1m1 + z0m1, x1m2 + z0m2, color, u1, v0, OverlayTexture.NO_OVERLAY, 15728880, 0.0F, 1.0F, 0.0F);
                pieceCount++;
            }
        }

        if (dev) {
            EntityShadowCache.recordShadowPrep(System.nanoTime() - t0, pieceCount);
        }
        ci.cancel();
    }
}
