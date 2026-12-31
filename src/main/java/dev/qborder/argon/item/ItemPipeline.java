package dev.qborder.argon.item;

//? if =26.2 {
/*import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.DynamicUniformStorage;
*///?} else if =26.3 {
/*import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
*///?} else {
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.qborder.argon.cfg.ArgonLog;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.TextureTransform;
//? if >=26.4 {
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.texture.TextureHandle;
//?} else {
/*import net.minecraft.client.renderer.texture.AbstractTexture;
*///?}
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryStack;

public final class ItemPipeline {
    public enum Kind {
        DROPPED,
        TUMBLE,
        GENERIC
    }

    public record Prepared(
        Kind kind,
        List<ItemMeshBatch> batches,
        GpuBufferSlice[] params,
        GpuBufferSlice baseTransform,
        GpuBufferSlice glintTransform,
        GpuBuffer indexBuffer,
        IndexType indexType,
        //? if >=26.4 {
        Map<Identifier, TextureHandle> textures,
        TextureHandle glintTexture
        //?} else {
        /*Map<Identifier, AbstractTexture> textures,
        AbstractTexture glintTexture
        *///?}
    ) {
    }

    public record PreparedShadows(
        GpuBuffer instances,
        int count,
        GpuBufferSlice params,
        GpuBufferSlice transform,
        //? if >=26.4 {
        TextureHandle texture
        //?} else {
        /*AbstractTexture texture
        *///?}
    ) {
    }

    static final VertexFormat DROPPED_FORMAT = VertexFormat.builder(1)
        .addAttribute("Translation", GpuFormat.RGB32_FLOAT)
        .addAttribute("Light", GpuFormat.RG16_UINT)
        .addAttribute("Animation", GpuFormat.RG32_FLOAT)
        .addAttribute("Copy", GpuFormat.RGBA32_FLOAT)
        .build();

    static final VertexFormat GENERIC_FORMAT = VertexFormat.builder(1)
        .addAttribute("Instance", 0, 16, GpuFormat.RGBA32_FLOAT, 4)
        .addAttribute("Animation", GpuFormat.RGBA32_FLOAT)
        .addAttribute("Data", GpuFormat.RG32_FLOAT)
        .addAttribute("InstanceNormal", 88, 12, GpuFormat.RGB32_FLOAT, 3)
        .addAttribute("CopyOffset", 20, GpuFormat.RGB32_FLOAT)
        .build();

    static final VertexFormat SHADOW_FORMAT = VertexFormat.builder(1)
        .addAttribute("Bounds", GpuFormat.RGBA32_FLOAT)
        .addAttribute("Shadow", GpuFormat.RGBA32_FLOAT)
        .addAttribute("Parameters", GpuFormat.RGBA32_FLOAT)
        .build();

    private static final VertexFormat CORNER_FORMAT = VertexFormat.builder(0)
        .addAttribute("Corner", GpuFormat.RG32_FLOAT)
        .build();

    private static final BindGroupLayout ITEM_DRAW_LAYOUT = BindGroupLayout.builder()
        .withUniform("ArgonItemDraw", UniformType.UNIFORM_BUFFER)
        .build();

    //? if =26.2 {
    /*private static final BindGroupLayout GLINT_LAYOUT = BindGroupLayout.builder()
        .withSampler("GlintSampler")
        .build();
    private static final Identifier ITEM_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_item_instanced_legacy");
    private static final Identifier SHADOW_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_item_shadow_legacy");
    private static DynamicUniformStorage<DrawData> uniforms;
    *///?} else {
    private static final BindGroupLayout GLINT_LAYOUT = BindGroupLayouts.GLINT_SAMPLER;
    private static final Identifier ITEM_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_item_instanced");
    private static final Identifier SHADOW_SHADER = Identifier.fromNamespaceAndPath("argon", "core/argon_item_shadow");
    private static DynamicGpuDataStorage<DrawData> uniforms;
    //?}

    private static final Map<String, RenderPipeline> PIPELINES = new HashMap<>();
    private static GpuBuffer cornerBuffer;
    private static boolean compileErrorLogged;

    private ItemPipeline() {
    }

    static RenderPipeline itemPipeline(Kind kind, boolean cull, boolean glint) {
        String key = kind.name() + (cull ? "_cull" : "") + (glint ? "_glint" : "");
        return PIPELINES.computeIfAbsent(key, name -> {
            RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("argon", "pipeline/item_instanced_" + name.toLowerCase(Locale.ROOT)))
                .withVertexShader(ITEM_SHADER)
                .withFragmentShader(ITEM_SHADER)
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(BindGroupLayouts.LIGHTING)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
                .withBindGroupLayout(ITEM_DRAW_LAYOUT)
                .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                .withVertexBinding(1, kind == Kind.GENERIC ? GENERIC_FORMAT : DROPPED_FORMAT)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(cull)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withDepthStencilState(DepthStencilState.DEFAULT);
            if (kind != Kind.DROPPED) {
                builder.withShaderDefine(kind.name());
            }
            if (glint) {
                builder.withShaderDefine("GLINT").withBindGroupLayout(GLINT_LAYOUT);
            }
            return builder.build();
        });
    }

    static RenderPipeline shadowPipeline() {
        return PIPELINES.computeIfAbsent("shadow", name -> RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("argon", "pipeline/item_shadow_instanced"))
            .withVertexShader(SHADOW_SHADER)
            .withFragmentShader(SHADOW_SHADER)
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(ITEM_DRAW_LAYOUT)
            .withVertexBinding(0, CORNER_FORMAT)
            .withVertexBinding(1, SHADOW_FORMAT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP)
            .withCull(false)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .build());
    }

    public static boolean ensureCompiled() {
        //? if =26.2 {
        /*for (Kind kind : Kind.values()) {
            for (int v = 0; v < 4; v++) {
                itemPipeline(kind, (v & 1) != 0, (v & 2) != 0);
            }
        }
        shadowPipeline();
        return true;
        *///?} else {
        for (Kind kind : Kind.values()) {
            for (int v = 0; v < 4; v++) {
                RenderPipeline p = itemPipeline(kind, (v & 1) != 0, (v & 2) != 0);
                //? if >=26.4 {
                if (RenderSystem.getCompiledPipelineNullable(p, RenderPassLayouts.COLOR_DEPTH.subpass(0)) == null) {
                //?} else {
                /*if (RenderSystem.getCompiledPipelineNullable(p) == null) {
                *///?}
                    if (!compileErrorLogged) {
                        compileErrorLogged = true;
                        ArgonLog.warn("failed compiling item pipeline {}", p.getLocation());
                    }
                    return false;
                }
            }
        }
        RenderPipeline sp = shadowPipeline();
        //? if >=26.4 {
        if (RenderSystem.getCompiledPipelineNullable(sp, RenderPassLayouts.COLOR_DEPTH.subpass(0)) == null) {
        //?} else {
        /*if (RenderSystem.getCompiledPipelineNullable(sp) == null) {
        *///?}
            if (!compileErrorLogged) {
                compileErrorLogged = true;
                ArgonLog.warn("failed compiling item shadow pipeline {}", sp.getLocation());
            }
            return false;
        }
        return true;
        //?}
    }

    public static void endFrame() {
        if (uniforms != null) {
            uniforms.endFrame();
        }
    }

    public static void invalidate() {
        PIPELINES.clear();
        compileErrorLogged = false;
    }

    public static void close() {
        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
        }
        if (cornerBuffer != null) {
            cornerBuffer.close();
            cornerBuffer = null;
        }
        PIPELINES.clear();
        compileErrorLogged = false;
    }

    static GpuBufferSlice writeDrawData(
        Vector3fc camera,
        float clock,
        float groundScale,
        boolean flat,
        Vector3fc center,
        Vector3fc halfSize
    ) {
        DrawData data = new DrawData(
            camera.x(), camera.y(), camera.z(), clock,
            groundScale, flat ? 1.0F : 0.0F,
            center.x(), center.y(), center.z(),
            halfSize.x(), halfSize.y(), halfSize.z()
        );
        //? if =26.2 {
        /*if (uniforms == null) {
            uniforms = new DynamicUniformStorage<>("Argon item draw UBO", 64, 16);
        }
        return uniforms.writeUniform(data);
        *///?} else {
        if (uniforms == null) {
            uniforms = new DynamicGpuDataStorageMapped<>("Argon item draw UBO", 64, GpuBuffer.USAGE_UNIFORM, 16);
        }
        return uniforms.writeData(data);
        //?}
    }

    static GpuBufferSlice writeTransform(Matrix4fc view, boolean glint) {
        Matrix4f texMat = glint ? TextureTransform.GLINT_TEXTURING.createMatrix() : new Matrix4f();
        return RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(view), texMat);
    }

    static GpuBuffer uploadSlice(GpuBuffer buffer, String label, ByteBuffer data, long capacityBytes, int first, int last) {
        if (buffer == null || buffer.size() < capacityBytes) {
            if (buffer != null) {
                buffer.close();
            }
            buffer = RenderSystem.getDevice().createBuffer(() -> label, GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, capacityBytes);
            first = 0;
        }
        if (first < last) {
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(first, last - first), data.slice(first, last - first));
        }
        return buffer;
    }

    private static void applyScissor(RenderPass pass) {
        //? if <26.4 {
        /*var scissor = RenderSystem.getScissorStateForRenderTypeDraws();
        if (scissor.enabled()) {
            pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
        } else {
            pass.disableScissor();
        }
        *///?}
    }

    public static Prepared prepare(Kind kind, List<ItemMeshBatch> batches, Matrix4fc view, Vector3fc camera, float clock) {
        int maxIndices = 0;
        boolean anyFoil = false;
        int n = batches.size();
        GpuBufferSlice[] params = new GpuBufferSlice[n];
        var texManager = Minecraft.getInstance().getTextureManager();
        //? if >=26.4 {
        Map<Identifier, TextureHandle> textures = new HashMap<>();
        //?} else {
        /*Map<Identifier, AbstractTexture> textures = new HashMap<>();
        *///?}

        for (int i = 0; i < n; i++) {
            ItemMeshBatch batch = batches.get(i);
            ItemModCompat.markSpritesActive(batch.sprites);
            batch.upload();
            params[i] = writeDrawData(camera, clock, batch.groundScaleY, batch.physics, batch.center, batch.halfSize);
            for (int m = 0, mLen = batch.meshes.size(); m < mLen; m++) {
                ItemMeshBatch.MeshPart part = batch.meshes.get(m);
                if (part.indexCount > maxIndices) {
                    maxIndices = part.indexCount;
                }
                textures.computeIfAbsent(part.texture, texManager::getTexture);
            }
            anyFoil |= batch.foil;
        }
        if (maxIndices == 0) {
            return null;
        }
        var seq = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer idxBuf = seq.getBuffer(maxIndices);
        return new Prepared(
            kind,
            List.copyOf(batches),
            params,
            writeTransform(view, false),
            anyFoil ? writeTransform(view, true) : null,
            idxBuf,
            seq.type(),
            textures,
            anyFoil ? texManager.getTexture(ItemFeatureRenderer.ENCHANTED_GLINT_ITEM) : null
        );
    }

    //? if =26.2 {
    /*public static int drawStandalone(Prepared prepared) {
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTextureView color = RenderSystem.outputColorTextureOverride != null
            ? RenderSystem.outputColorTextureOverride
            : target.getColorTextureView();
        GpuTextureView depth = target.useDepth
            ? (RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView())
            : null;
        try (RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Argon instanced items", color, Optional.empty(), depth, OptionalDouble.empty())) {
            return draw(pass, prepared);
        }
    }

    public static void drawShadowsStandalone(PreparedShadows prepared) {
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTextureView color = RenderSystem.outputColorTextureOverride != null
            ? RenderSystem.outputColorTextureOverride
            : target.getColorTextureView();
        GpuTextureView depth = target.useDepth
            ? (RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView())
            : null;
        try (RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Argon item shadows", color, Optional.empty(), depth, OptionalDouble.empty())) {
            drawShadows(pass, prepared);
        }
    }
    *///?}

    public static int draw(RenderPass pass, Prepared prepared) {
        var lightmap = Minecraft.getInstance().gameRenderer.lightmap();
        var lightSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        //? if >=26.4 {
        TextureHandle glintTex = prepared.glintTexture();
        //?} else {
        /*AbstractTexture glintTex = prepared.glintTexture();
        *///?}
        int draws = 0;

        pass.pushDebugGroup(() -> "Argon " + prepared.kind().name().toLowerCase(Locale.ROOT) + " items");
        try {
            applyScissor(pass);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setIndexBuffer(prepared.indexBuffer(), prepared.indexType());
            List<ItemMeshBatch> batches = prepared.batches();
            for (int i = 0, n = batches.size(); i < n; i++) {
                ItemMeshBatch batch = batches.get(i);
                if (batch.instances == null || batch.closed) {
                    continue;
                }
                pass.setVertexBuffer(1, batch.instances.slice());
                for (int m = 0, mLen = batch.meshes.size(); m < mLen; m++) {
                    ItemMeshBatch.MeshPart part = batch.meshes.get(m);
                    RenderPipeline pipeline = itemPipeline(prepared.kind(), part.cull, batch.foil);
                    //? if =26.2 {
                    /*pass.setPipeline(pipeline);
                    *///?} else if =26.3 {
                    /*var compiled = RenderSystem.getCompiledPipelineNullable(pipeline);
                    if (compiled == null) {
                        return draws;
                    }
                    pass.setPipeline(compiled);
                    *///?} else {
                    var compiled = RenderSystem.getCompiledPipelineNullable(pipeline, pass.activeSubpass());
                    if (compiled == null) {
                        return draws;
                    }
                    pass.setPipeline(compiled);
                    //?}
                    pass.setUniform("DynamicTransforms", batch.foil ? prepared.glintTransform() : prepared.baseTransform());
                    pass.setUniform("ArgonItemDraw", prepared.params()[i]);
                    //? if >=26.4 {
                    TextureHandle tex = prepared.textures().get(part.texture);
                    pass.setUniform("Sampler2", lightmap, lightSampler);
                    pass.setUniform("Sampler0", tex.textureView(), tex.sampler());
                    if (batch.foil) {
                        pass.setUniform("GlintSampler", glintTex.textureView(), glintTex.sampler());
                    }
                    //?} else if =26.3 {
                    /*AbstractTexture tex = prepared.textures().get(part.texture);
                    pass.setUniform("Sampler2", lightmap, lightSampler);
                    pass.setUniform("Sampler0", tex.getTextureView(), tex.getSampler());
                    if (batch.foil) {
                        pass.setUniform("GlintSampler", glintTex.getTextureView(), glintTex.getSampler());
                    }
                    *///?} else {
                    /*AbstractTexture tex = prepared.textures().get(part.texture);
                    pass.bindTexture("Sampler2", lightmap, lightSampler);
                    pass.bindTexture("Sampler0", tex.getTextureView(), tex.getSampler());
                    if (batch.foil) {
                        pass.bindTexture("GlintSampler", glintTex.getTextureView(), glintTex.getSampler());
                    }
                    *///?}
                    pass.setVertexBuffer(0, part.vertices.slice());
                    pass.drawIndexed(part.indexCount, batch.count, 0, 0, 0);
                    draws++;
                }
            }
        } finally {
            pass.popDebugGroup();
        }
        return draws;
    }

    public static PreparedShadows prepareShadows(GpuBuffer instances, int count, Matrix4fc view, Vector3fc camera, Identifier texture) {
        if (cornerBuffer == null) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer data = stack.malloc(32);
                data.putFloat(0.0F).putFloat(0.0F)
                    .putFloat(0.0F).putFloat(1.0F)
                    .putFloat(1.0F).putFloat(0.0F)
                    .putFloat(1.0F).putFloat(1.0F)
                    .flip();
                cornerBuffer = RenderSystem.getDevice().createBuffer(() -> "Argon item shadow corners", GpuBuffer.USAGE_VERTEX, data);
            }
        }
        return new PreparedShadows(
            instances,
            count,
            writeDrawData(camera, 0.0F, 0.0F, false, camera, camera),
            writeTransform(view, false),
            Minecraft.getInstance().getTextureManager().getTexture(texture)
        );
    }

    public static void drawShadows(RenderPass pass, PreparedShadows prepared) {
        //? if >=26.4 {
        TextureHandle shadowTex = prepared.texture();
        //?} else {
        /*AbstractTexture shadowTex = prepared.texture();
        *///?}
        pass.pushDebugGroup(() -> "Argon dropped item shadows");
        try {
            applyScissor(pass);
            RenderSystem.bindDefaultUniforms(pass);
            RenderPipeline pipeline = shadowPipeline();
            //? if =26.2 {
            /*pass.setPipeline(pipeline);
            *///?} else if =26.3 {
            /*var compiled = RenderSystem.getCompiledPipelineNullable(pipeline);
            if (compiled == null) {
                return;
            }
            pass.setPipeline(compiled);
            *///?} else {
            var compiled = RenderSystem.getCompiledPipelineNullable(pipeline, pass.activeSubpass());
            if (compiled == null) {
                return;
            }
            pass.setPipeline(compiled);
            //?}
            pass.setUniform("DynamicTransforms", prepared.transform());
            pass.setUniform("ArgonItemDraw", prepared.params());
            //? if >=26.4 {
            pass.setUniform("Sampler0", shadowTex.textureView(), shadowTex.sampler());
            //?} else if =26.3 {
            /*pass.setUniform("Sampler0", shadowTex.getTextureView(), shadowTex.getSampler());
            *///?} else {
            /*pass.bindTexture("Sampler0", shadowTex.getTextureView(), shadowTex.getSampler());
            *///?}
            pass.setVertexBuffer(0, cornerBuffer.slice());
            pass.setVertexBuffer(1, prepared.instances().slice());
            pass.draw(4, prepared.count(), 0, 0);
        } finally {
            pass.popDebugGroup();
        }
    }

    private record DrawData(
        float x, float y, float z, float clock,
        float groundScale, float flat,
        float centerX, float centerY, float centerZ,
        float halfX, float halfY, float halfZ
    ) implements
        //? if =26.2 {
        /*DynamicUniformStorage.DynamicUniform
        *///?} else {
        DynamicGpuDataStorage.DynamicGpuData
        //?}
    {
        @Override
        public void write(ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer)
                .putVec4(x, y, z, clock)
                .putVec4(groundScale, 0.0F, flat, 0.0F)
                .putVec4(centerX, centerY, centerZ, 0.0F)
                .putVec4(halfX, halfY, halfZ, 0.0F);
        }
    }
}
