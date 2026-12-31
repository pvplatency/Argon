package dev.qborder.argon.item;

//? if =26.2 {
/*import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.shaders.ShaderType;
*///?} else {
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderType;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.ItemClusterRenderState;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3fc;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

public final class ItemMeshBatch implements AutoCloseable {
    public static final int DROPPED_STRIDE = 40;
    public static final int GENERIC_STRIDE = 144;
    private static final int OVERLAY_NO_FLASH = 65537;
    private static final Identifier CORE_ITEM_SHADER = Identifier.withDefaultNamespace("core/item");
    //? if >=26.4 {
    private static final java.lang.reflect.Field NON_OIT_PIPELINE_FIELD;

    static {
        java.lang.reflect.Field f;
        try {
            f = net.minecraft.client.renderer.rendertype.RenderType.class.getDeclaredField("nonOitPipeline");
            f.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("missing RenderType.nonOitPipeline", e);
        }
        NON_OIT_PIPELINE_FIELD = f;
    }

    private static com.mojang.blaze3d.pipeline.RenderPipeline resolvePipeline(net.minecraft.client.renderer.rendertype.RenderType rt) {
        try {
            return (com.mojang.blaze3d.pipeline.RenderPipeline) NON_OIT_PIPELINE_FIELD.get(rt);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
    //?}

    public final ItemStack stack;
    public final List<Object> modelTokens;
    public final List<MeshPart> meshes = new ArrayList<>();
    public final List<TextureAtlasSprite> sprites = new ArrayList<>();
    public final float groundScaleY;
    public final float copySpacing;
    public final float[] copyOffsets = new float[15];
    public final int stride;
    public final boolean dropped;
    public final boolean physics;
    public final boolean gui3d;
    public final boolean foil;
    public final Vector3f center = new Vector3f();
    public final Vector3f halfSize = new Vector3f();

    public GpuBuffer instances;
    public long meshBytes;
    public int count;
    public int capacity;
    public int lastFrame;
    public boolean flushed;
    public boolean closed;
    public boolean physicsMoving;
    public int updateCount;
    public int updateCapacity;
    public int retainedCount;

    private ByteBuffer data;
    private ByteBuffer previous;
    private ByteBuffer updateData;
    private boolean updatePhysicsMoving;
    private int gpuCapacity;
    private int uploadedCount;
    private boolean dirty;

    public static final class MeshPart implements AutoCloseable {
        public final Identifier texture;
        public final boolean cull;
        public final GpuBuffer vertices;
        public final int indexCount;

        MeshPart(Identifier texture, boolean cull, ByteBuffer vertexData, int vertexCount) {
            this.texture = texture;
            this.cull = cull;
            this.vertices = RenderSystem.getDevice().createBuffer(() -> "Argon item mesh", GpuBuffer.USAGE_VERTEX, vertexData);
            this.indexCount = (vertexCount / 4) * 6;
        }

        @Override
        public void close() {
            this.vertices.close();
        }
    }

    public record Layer(PoseStack.Pose pose, List<BakedQuad> quads, int[] tints) {
    }

    private record MaterialKey(Identifier texture, boolean cull) {
    }

    public ItemMeshBatch(
        ItemStack stack,
        List<Object> modelTokens,
        AABB bounds,
        List<Layer> layers,
        ItemStackRenderState.FoilType foilType,
        boolean dropped,
        boolean physics
    ) {
        this.stack = stack.copy();
        this.modelTokens = modelTokens.isEmpty() ? List.of() : List.copyOf(modelTokens);
        this.dropped = dropped;
        this.physics = dropped && physics;
        this.stride = dropped ? DROPPED_STRIDE : GENERIC_STRIDE;
        this.foil = foilType == ItemStackRenderState.FoilType.STANDARD;
        this.groundScaleY = (float) (-bounds.minY + 0.0625) * 4.0F;
        this.gui3d = bounds.getZsize() > 0.0625;
        this.copySpacing = this.gui3d ? 0.0F : (float) bounds.getZsize() * 1.5F;

        RandomSource rng = RandomSource.create(ItemClusterRenderState.getSeedForItemStack(stack));
        float spread = this.gui3d ? 0.15F : 0.075F;
        for (int c = 1; c < 5; c++) {
            int off = c * 3;
            this.copyOffsets[off] = (rng.nextFloat() * 2.0F - 1.0F) * spread;
            this.copyOffsets[off + 1] = (rng.nextFloat() * 2.0F - 1.0F) * spread;
            if (this.gui3d) {
                this.copyOffsets[off + 2] = (rng.nextFloat() * 2.0F - 1.0F) * spread;
            }
        }

        buildMeshes(layers, foilType);
    }

    public ItemMeshBatch(ItemFeatureRenderer.Submit submit) {
        this(
            ItemStack.EMPTY,
            List.of(),
            new AABB(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
            List.of(new Layer(new PoseStack().last(), submit.quads(), submit.tintLayers())),
            submit.foilType(),
            false,
            false
        );
    }

    private void buildMeshes(List<Layer> layers, ItemStackRenderState.FoilType foilType) {
        if (foilType == ItemStackRenderState.FoilType.SPECIAL || layers.isEmpty()) {
            throw new IllegalArgumentException("unsupported item submission");
        }
        Map<MaterialKey, ByteBufferBuilder> allocators = new LinkedHashMap<>();
        Map<MaterialKey, BufferBuilder> builders = new LinkedHashMap<>();
        QuadInstance qi = new QuadInstance();
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f pt = new Vector3f();

        try {
            for (int l = 0, lLen = layers.size(); l < lLen; l++) {
                Layer layer = layers.get(l);
                List<BakedQuad> quads = layer.quads();
                int[] tints = layer.tints();
                PoseStack.Pose pose = layer.pose();
                for (int i = 0, n = quads.size(); i < n; i++) {
                    BakedQuad quad = quads.get(i);
                    BakedQuad.MaterialInfo mat = quad.materialInfo();
                    TextureAtlasSprite sprite = mat.sprite();
                    if (!this.sprites.contains(sprite)) {
                        this.sprites.add(sprite);
                    }
                    if (mat.itemRenderType().hasBlending()) {
                        throw new IllegalArgumentException("translucent item material");
                    }
                    //? if >=26.4 {
                    var pipeline = resolvePipeline(mat.itemRenderType());
                    //?} else {
                    /*var pipeline = mat.itemRenderType().pipeline();
                    *///?}
                    //? if =26.2 {
                    /*if (!CORE_ITEM_SHADER.equals(pipeline.getVertexShader())
                        || !CORE_ITEM_SHADER.equals(pipeline.getFragmentShader())) {
                        throw new IllegalArgumentException("custom item shader");
                    }
                    *///?} else {
                    var shaders = pipeline.getShaders();
                    if (!CORE_ITEM_SHADER.equals(shaders.get(ShaderType.VERTEX))
                        || !CORE_ITEM_SHADER.equals(shaders.get(ShaderType.FRAGMENT))) {
                        throw new IllegalArgumentException("custom item shader");
                    }
                    //?}
                    MaterialKey key = new MaterialKey(sprite.atlasLocation(), pipeline.isCull());
                    BufferBuilder builder = builders.get(key);
                    if (builder == null) {
                        ByteBufferBuilder allocator = new ByteBufferBuilder(4096);
                        allocators.put(key, allocator);
                        builder = new BufferBuilder(allocator, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
                        builders.put(key, builder);
                    }
                    int tintIdx = mat.tintIndex();
                    qi.setColor(tintIdx >= 0 && tintIdx < tints.length ? tints[tintIdx] : -1);
                    qi.setLightCoords(0);
                    qi.setOverlayCoords(OVERLAY_NO_FLASH);
                    builder.putBakedQuad(pose, quad, qi);
                }
            }

            for (Map.Entry<MaterialKey, BufferBuilder> entry : builders.entrySet()) {
                try (MeshData mesh = entry.getValue().build()) {
                    if (mesh == null) {
                        continue;
                    }
                    ByteBuffer vb = mesh.vertexBuffer();
                    int vStride = DefaultVertexFormat.ENTITY.getVertexSize();
                    int vCount = mesh.drawState().vertexCount();
                    for (int i = 0; i < vCount; i++) {
                        int base = i * vStride;
                        if (this.physics) {
                            pt.set(vb.getFloat(base), vb.getFloat(base + 4), vb.getFloat(base + 8));
                            min.min(pt);
                            max.max(pt);
                        }
                        int alpha = vb.get(base + 15) & 0xFF;
                        if (alpha != 0 && alpha != 255) {
                            throw new IllegalArgumentException("translucent vertex alpha");
                        }
                    }
                    MeshPart part = new MeshPart(entry.getKey().texture, entry.getKey().cull, vb, vCount);
                    this.meshes.add(part);
                    this.meshBytes += vb.remaining() + part.indexCount * 4L;
                }
            }

            if (this.physics) {
                this.halfSize.set(max).sub(min).mul(0.5F);
                this.center.set(min).add(this.halfSize);
            }
            if (this.meshes.isEmpty()) {
                throw new IllegalArgumentException("empty item mesh");
            }
        } catch (RuntimeException e) {
            close();
            throw e;
        } finally {
            for (ByteBufferBuilder allocator : allocators.values()) {
                allocator.close();
            }
        }
    }

    public void addGeneric(
        Matrix4fc matrix,
        Matrix3fc normal,
        float ageOffset,
        float phase,
        boolean animated,
        int light,
        boolean bob,
        float x,
        float y,
        float z
    ) {
        this.dirty = true;
        ensureCapacity(1);
        int off = this.count++ * this.stride;
        matrix.get(off, this.data);
        this.data.putFloat(off + 64, ageOffset);
        this.data.putFloat(off + 68, phase);
        this.data.putFloat(off + 72, animated ? 1.0F : 0.0F);
        this.data.putFloat(off + 76, bob ? 1.0F : 0.0F);
        this.data.putFloat(off + 80, light & 0xFFFF);
        this.data.putFloat(off + 84, light >>> 16);
        normal.get(off + 88, this.data);
        this.data.putFloat(off + 124, x);
        this.data.putFloat(off + 128, y);
        this.data.putFloat(off + 132, z);
        this.data.putLong(off + 136, 0L);
    }

    public void addDropped(
        float x,
        float y,
        float z,
        float age,
        float phase,
        int light,
        boolean bob,
        boolean spread,
        int copies,
        float rate
    ) {
        this.dirty = true;
        ensureCapacity(copies);
        long addr = MemoryUtil.memAddress(this.data) + (long) this.count * this.stride;
        float mid = (copies - 1) * 0.5F;
        for (int c = 0; c < copies; c++) {
            int off = c * 3;
            MemoryUtil.memPutFloat(addr, x);
            MemoryUtil.memPutFloat(addr + 4L, y);
            MemoryUtil.memPutFloat(addr + 8L, z);
            MemoryUtil.memPutInt(addr + 12L, light);
            MemoryUtil.memPutFloat(addr + 16L, age);
            MemoryUtil.memPutFloat(addr + 20L, phase);
            MemoryUtil.memPutFloat(addr + 24L, spread ? this.copyOffsets[off] : 0.0F);
            MemoryUtil.memPutFloat(addr + 28L, spread ? this.copyOffsets[off + 1] : 0.0F);
            float zOff;
            if (this.physics) {
                zOff = this.gui3d ? -1.0F + (spread ? this.copyOffsets[off + 2] : 0.0F) : c;
            } else {
                zOff = (c - mid) * this.copySpacing + (spread ? this.copyOffsets[off + 2] : 0.0F);
            }
            MemoryUtil.memPutFloat(addr + 32L, zOff);
            MemoryUtil.memPutFloat(addr + 36L, this.physics ? rate : (bob ? 1.0F : 0.0F));
            addr += this.stride;
        }
        this.count += copies;
        this.physicsMoving |= this.physics && rate != 0.0F;
    }

    private void ensureCapacity(int additional) {
        int needed = this.count + additional;
        if (needed <= this.capacity) {
            return;
        }
        int next = Math.max(64, Math.max(this.capacity * 2, needed));
        long bytes = (long) next * this.stride;
        this.capacity = next;
        this.data = this.data == null ? MemoryUtil.memAlloc((int) bytes) : MemoryUtil.memRealloc(this.data, (int) bytes);
        if (this.previous == null || this.previous.capacity() < bytes) {
            this.previous = this.previous == null ? MemoryUtil.memAlloc((int) bytes) : MemoryUtil.memRealloc(this.previous, (int) bytes);
        }
    }

    public void swapUpdate() {
        ByteBuffer tmpData = this.data;
        this.data = this.updateData;
        this.updateData = tmpData;
        int tmpCount = this.count;
        this.count = this.updateCount;
        this.updateCount = tmpCount;
        int tmpCap = this.capacity;
        this.capacity = this.updateCapacity;
        this.updateCapacity = tmpCap;
        boolean tmpMoving = this.physicsMoving;
        this.physicsMoving = this.updatePhysicsMoving;
        this.updatePhysicsMoving = tmpMoving;
        this.dirty = true;
    }

    public long upload() {
        if (!this.dirty && this.uploadedCount == this.count && this.gpuCapacity >= this.capacity) {
            return 0L;
        }
        int bytes = this.count * this.stride;
        int first = 0;
        int last = bytes;
        if (this.gpuCapacity < this.capacity) {
            this.gpuCapacity = this.capacity;
            if (this.instances != null) {
                this.instances.close();
                this.instances = null;
            }
        } else {
            int common = Math.min(this.count, this.uploadedCount) * this.stride;
            first = this.data.slice(0, common).mismatch(this.previous.slice(0, common));
            if (first < 0) {
                first = common;
            }
            if (this.count <= this.uploadedCount && first < bytes) {
                while (last > first && this.data.get(last - 1) == this.previous.get(last - 1)) {
                    last--;
                }
            }
        }
        if (first < last) {
            first &= ~3;
            last = Math.min(bytes, (last + 3) & ~3);
            this.instances = ItemPipeline.uploadSlice(
                this.instances,
                "Argon item instances",
                this.data,
                (long) this.capacity * this.stride,
                first,
                last
            );
            long src = MemoryUtil.memAddress(this.data) + first;
            long dst = MemoryUtil.memAddress(this.previous) + first;
            MemoryUtil.memCopy(src, dst, last - first);
        }
        this.uploadedCount = this.count;
        this.dirty = false;
        return Math.max(0, last - first);
    }

    @Override
    public void close() {
        this.closed = true;
        for (int i = 0, n = this.meshes.size(); i < n; i++) {
            this.meshes.get(i).close();
        }
        this.meshes.clear();
        if (this.instances != null) {
            this.instances.close();
            this.instances = null;
        }
        if (this.data != null) {
            MemoryUtil.memFree(this.data);
            this.data = null;
        }
        if (this.updateData != null) {
            MemoryUtil.memFree(this.updateData);
            this.updateData = null;
        }
        if (this.previous != null) {
            MemoryUtil.memFree(this.previous);
            this.previous = null;
        }
    }
}
