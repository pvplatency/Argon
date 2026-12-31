package dev.qborder.argon.entity;

//? if =26.2 {
/*import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.VertexFormat;
*///?} else if =26.3 {
/*import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
*///?} else {
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
//?}
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class EntityInstancedPipelines {
    public enum Variant {
        SOLID(true, false, false),
        CUTOUT(true, true, false),
        CUTOUT_NO_CULL(false, true, false),
        TRANSLUCENT(false, true, true),
        UNSUPPORTED(false, false, false);

        final boolean cull;
        final boolean alphaCutout;
        final boolean translucent;

        Variant(boolean cull, boolean alphaCutout, boolean translucent) {
            this.cull = cull;
            this.alphaCutout = alphaCutout;
            this.translucent = translucent;
        }
    }

    private static final java.util.IdentityHashMap<RenderType, Variant> VARIANT_CACHE = new java.util.IdentityHashMap<>();

    //? if =26.2 {
    /*private static final Identifier VERT_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_entity_instanced_legacy");
    private static final Identifier FRAG_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_entity_instanced_legacy");
    *///?} else {
    private static final Identifier VERT_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_entity_instanced");
    private static final Identifier FRAG_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_entity_instanced");
    //?}

    private static VertexFormat vertexFormat;
    private static BindGroupLayout instancedLayout;
    private static final Map<Variant, RenderPipeline> PIPELINES = new EnumMap<>(Variant.class);

    private EntityInstancedPipelines() {
    }

    public static VertexFormat vertexFormat() {
        if (vertexFormat == null) {
            vertexFormat = VertexFormat.builder(0)
                .addAttribute("Position", GpuFormat.RGB32_FLOAT)
                .addAttribute("Normal", GpuFormat.RGB32_FLOAT)
                .addAttribute("UV0", GpuFormat.RG32_FLOAT)
                .addAttribute("BoneIndex", GpuFormat.R32_FLOAT)
                .build();
        }
        return vertexFormat;
    }

    public static BindGroupLayout instancedLayout() {
        if (instancedLayout == null) {
            instancedLayout = BindGroupLayout.builder()
                .withUniform("ArgonEntityData", UniformType.UNIFORM_BUFFER)
                .build();
        }
        return instancedLayout;
    }

    public static RenderPipeline pipeline(Variant variant) {
        RenderPipeline existing = PIPELINES.get(variant);
        if (existing != null) {
            return existing;
        }
        RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation("argon/pipeline/entity_instanced_" + variant.name().toLowerCase())
            .withVertexShader(VERT_SHADER)
            .withFragmentShader(FRAG_SHADER)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.LIGHTING)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
            .withBindGroupLayout(instancedLayout())
            .withVertexBinding(0, vertexFormat())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withCull(variant.cull);

        if (variant.alphaCutout) {
            builder.withShaderDefine("ALPHA_CUTOUT", 0.1F);
        }
        if (!variant.cull) {
            builder.withShaderDefine("PER_FACE_LIGHTING");
        }
        if (variant.translucent) {
            builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
        } else {
            builder.withColorTargetState(ColorTargetState.DEFAULT);
        }

        RenderPipeline created = builder.build();
        PIPELINES.put(variant, created);
        return created;
    }

    public static Variant classify(RenderType renderType) {
        Variant cached = VARIANT_CACHE.get(renderType);
        if (cached != null) {
            return cached == Variant.UNSUPPORTED ? null : cached;
        }
        Variant resolved = classifySlow(renderType);
        VARIANT_CACHE.put(renderType, resolved == null ? Variant.UNSUPPORTED : resolved);
        return resolved;
    }

    private static Variant classifySlow(RenderType renderType) {
        String raw = renderType.toString();
        if (raw == null) {
            return null;
        }
        String name = extractRenderTypeName(raw);
        return switch (name) {
            case "entity_solid" -> Variant.SOLID;
            case "entity_cutout_cull" -> Variant.CUTOUT;
            case "entity_cutout", "entity_cutout_no_cull" -> Variant.CUTOUT_NO_CULL;
            case "entity_translucent_cull", "entity_translucent_cull_item_target", "entity_translucent" -> Variant.TRANSLUCENT;
            default -> null;
        };
    }

    private static String extractRenderTypeName(String raw) {
        int start = raw.startsWith("RenderType[") ? 11 : 0;
        int colon = raw.indexOf(':', start);
        int end = colon >= 0 ? colon : raw.indexOf(']', start);
        return end >= start ? raw.substring(start, end) : raw;
    }

    public static void invalidate() {
        PIPELINES.clear();
        VARIANT_CACHE.clear();
    }
}
