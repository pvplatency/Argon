package dev.qborder.argon.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? if >=26.4 {
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
//?} else if >=26.3 {
/*import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
*///?} else {
/*import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
*///?}
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.4 {
import net.minecraft.client.gui.GuiPipeline;
//?}
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

public final class TextRenderCache {
    public interface Holder {
        TextRenderCache argonText$data();
    }

    private static final int PLACED_LIMIT = 8192;
    private static final IdentityHashMap<FormattedCharSequence, TextRenderCache> PLACED = new IdentityHashMap<>();

    private static int quadFrame;
    private static long quadNanos;
    private static long quadBudget = 1_000_000L;

    private boolean boundsKnown;
    private @Nullable ScreenRectangle bounds;
    private @Nullable Matrix3x2f boundsPose;
    private @Nullable ScreenRectangle transformedBounds;

    private Run @Nullable [] runs;
    private Run @Nullable [] boldRuns;
    private boolean bold;
    private long since = TextEngine.frameNanos;
    private long seen = TextEngine.frameNanos;
    private @Nullable List<GlyphCache.QuadPage> quadPages;
    private int evictions = -1;
    private int resets = GlyphCache.resets;
    private long touched;

    private @Nullable FormattedCharSequence key;
    private @Nullable Font font;
    private float x;
    private float y;
    private float dx;
    private float dy;
    private int color;
    private int background;
    private int submitted;
    private boolean shadow;
    private boolean includeEmpty;
    private long used;
    private TextRenderable @Nullable [] layout;
    private TextRenderable @Nullable [] world;

    public static void place(
        Font.PreparedText prepared,
        Font font,
        FormattedCharSequence text,
        float x,
        float y,
        int color,
        boolean shadow,
        boolean includeEmpty,
        int background
    ) {
        if (!((Object) prepared instanceof Holder holder) || !RenderSystem.isOnRenderThread()) {
            return;
        }
        TextRenderCache data = holder.argonText$data();
        if (data.font != null) {
            return;
        }
        data.font = font;
        data.key = text;
        data.x = x;
        data.y = y;
        data.color = color;
        data.background = background;
        data.shadow = shadow;
        data.includeEmpty = includeEmpty;
        data.layout = visit(prepared);
        TextRenderCache from = PLACED.get(text);
        if (from != null
            && from.font == font
            && from.color == color
            && from.background == background
            && from.shadow == shadow
            && from.includeEmpty == includeEmpty
            && from.layout != null) {
            data.follow(from);
        }
    }

    private void follow(TextRenderCache from) {
        float offsetX = this.x - (from.x - from.dx);
        float offsetY = this.y - (from.y - from.dy);
        if (!sameLayout(from.layout, this.layout, offsetX, offsetY)) {
            return;
        }
        this.layout = from.layout;
        this.dx = offsetX;
        this.dy = offsetY;
        this.runs = copyRuns(from.runs);
        this.boldRuns = copyRuns(from.boldRuns);
        this.bold = from.bold;
        this.quadPages = from.quadPages == null ? null : new ArrayList<>(from.quadPages);
        this.resets = from.resets;
        this.since = from.since;
        this.seen = from.seen;
    }

    private static Run @Nullable [] copyRuns(Run @Nullable [] runs) {
        return runs == null ? null : Arrays.stream(runs).map(Run::copy).toArray(Run[]::new);
    }

    private static boolean sameLayout(TextRenderable[] origin, TextRenderable[] moved, float dx, float dy) {
        if (origin.length != moved.length) {
            return false;
        }
        for (int i = 0; i < origin.length; i++) {
            if (!(origin[i] instanceof BakedSheetGlyph.GlyphInstance a)
                || !(moved[i] instanceof BakedSheetGlyph.GlyphInstance b)
                || a.glyph() != b.glyph()
                || a.x() + dx != b.x()
                || a.y() + dy != b.y()
                || a.color() != b.color()
                || a.shadowColor() != b.shadowColor()
                || a.boldOffset() != b.boldOffset()
                || a.shadowOffset() != b.shadowOffset()
                || (a.style() != b.style() && !a.style().equals(b.style()))) {
                return false;
            }
        }
        return true;
    }

    private void register() {
        this.used = TextEngine.frameNanos;
        if (this.key != null && this.submitted != 0 && this.submitted != TextEngine.frames) {
            if (PLACED.size() < PLACED_LIMIT) {
                PLACED.put(this.key, this);
            }
            this.key = null;
        }
        this.submitted = TextEngine.frames;
    }

    static void sweep(long cutoff) {
        PLACED.values().removeIf(data -> data.used < cutoff);
    }

    static void forget() {
        PLACED.clear();
    }

    public @Nullable ScreenRectangle bounds(Font.PreparedText prepared, Operation<ScreenRectangle> original) {
        if (!this.boundsKnown) {
            this.bounds = original.call(prepared);
            this.boundsKnown = true;
        }
        return this.bounds;
    }

    public ScreenRectangle transformedBounds(ScreenRectangle bounds, Matrix3x2fc pose, Operation<ScreenRectangle> original) {
        if (this.boundsPose == null || !this.boundsPose.equals(pose)) {
            this.transformedBounds = original.call(bounds, pose);
            this.boundsPose = new Matrix3x2f(pose);
        }
        return this.transformedBounds;
    }

    public static void submit(GuiRenderState state, GuiTextRenderState text) {
        Font.PreparedText prepared = text.ensurePrepared();
        TextRenderCache data = (Object) prepared instanceof Holder holder ? holder.argonText$data() : new TextRenderCache();
        data.checkQuadPages();
        data.register();
        if (data.runs == null) {
            data.runs = data.collectRuns(prepared, false);
        }
        Matrix3x2fc pose = data.dx == 0f && data.dy == 0f ? text.pose : new Matrix3x2f(text.pose).translate(data.dx, data.dy);
        if (TextEngine.stringQuads && data.quadPages == null && TextEngine.bakeTextColors && data.steady() && quadTimeLeft()) {
            long start = System.nanoTime();
            data.runs = data.stringQuads(data.runs, false);
            data.boldRuns = data.boldRuns == null ? null : data.stringQuads(data.boldRuns, false);
            spent(start);
        }
        Run[] activeRuns = data.runs;
        if (data.bold && TextEngine.bakedVariants && boldIsExact(pose) && (data.boldRuns != null || data.quadPages == null || quadTimeLeft())) {
            if (data.boldRuns == null) {
                long start = System.nanoTime();
                Run[] bakedBold = data.collectRuns(prepared, true);
                data.boldRuns = data.quadPages != null ? data.stringQuads(bakedBold, false) : bakedBold;
                spent(start);
            }
            activeRuns = data.boldRuns;
        }
        for (Run run : activeRuns) {
            state.addGlyphToCurrentLayer(new Element(pose, run, text.scissor));
        }
    }

    private Run[] stringQuads(Run[] runs, boolean world) {
        if (this.quadPages == null) {
            this.quadPages = new ArrayList<>(1);
        }
        return GlyphCache.stringQuads(runs, world, this.quadPages);
    }

    private static boolean quadTimeLeft() {
        if (quadFrame != TextEngine.frames) {
            quadNanos = Math.max(0L, quadNanos - quadBudget * (TextEngine.frames - quadFrame));
            quadFrame = TextEngine.frames;
            quadBudget = Math.clamp(TextEngine.frameTime / 20L, 100_000L, 1_000_000L);
        }
        return quadNanos < quadBudget;
    }

    private static void spent(long start) {
        quadNanos += System.nanoTime() - start;
    }

    private void checkQuadPages() {
        if (this.resets != GlyphCache.resets) {
            this.resets = GlyphCache.resets;
            this.dropBaked();
            return;
        }
        if (this.quadPages == null || (this.evictions == GlyphCache.evictions && TextEngine.frameNanos - this.touched < 250_000_000L)) {
            return;
        }
        this.evictions = GlyphCache.evictions;
        this.touched = TextEngine.frameNanos;
        for (GlyphCache.QuadPage page : this.quadPages) {
            if (page.evicted) {
                this.dropBaked();
                return;
            }
            page.used = TextEngine.frameNanos;
        }
    }

    private void dropBaked() {
        this.quadPages = null;
        this.runs = null;
        this.boldRuns = null;
        this.world = null;
    }

    private boolean steady() {
        if (TextEngine.frameNanos - this.seen > 250_000_000L) {
            this.since = TextEngine.frameNanos;
        }
        this.seen = TextEngine.frameNanos;
        return this.seen - this.since > 2_000_000_000L;
    }

    private static boolean boldIsExact(Matrix3x2fc pose) {
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        float scale = pose.m00() * gui;
        float px = pose.m20() * gui;
        float py = pose.m21() * gui;
        return pose.m01() == 0f
            && pose.m10() == 0f
            && pose.m11() == pose.m00()
            && scale >= 1f
            && scale <= 4f
            && scale == (int) scale
            && px == (int) px
            && py == (int) py;
    }

    public static void visitWorld(Font.PreparedText prepared, Font.GlyphVisitor visitor, Operation<Void> original) {
        TextRenderable[] baked = bakedWorld(prepared);
        if (baked == null) {
            original.call(prepared, visitor);
            return;
        }
        for (TextRenderable renderable : baked) {
            visitor.acceptRenderable(renderable);
        }
    }

    private static TextRenderable @Nullable [] bakedWorld(Font.PreparedText prepared) {
        TextRenderCache data = TextEngine.enabled
            && TextEngine.stringQuads
            && TextEngine.bakeTextColors
            && RenderSystem.isOnRenderThread()
            && (Object) prepared instanceof Holder holder
            && holder.argonText$data().dx == 0f
            && holder.argonText$data().dy == 0f ? holder.argonText$data() : null;
        if (data == null) {
            return null;
        }
        data.checkQuadPages();
        if (data.world == null && data.steady() && quadTimeLeft()) {
            long start = System.nanoTime();
            data.world = Arrays.stream(data.stringQuads(data.collectRuns(prepared, false), true))
                .flatMap(run -> run.glyphs.stream())
                .toArray(TextRenderable[]::new);
            spent(start);
        }
        return data.world == null || data.world.length == 0 ? null : data.world;
    }

    private static TextRenderable[] visit(Font.PreparedText prepared) {
        List<TextRenderable> out = new ArrayList<>();
        prepared.visit(new Font.GlyphVisitor() {
            @Override
            public void acceptRenderable(TextRenderable renderable) {
                out.add(renderable);
            }
        });
        return out.toArray(TextRenderable[]::new);
    }

    private Run[] collectRuns(Font.PreparedText prepared, boolean bakeBold) {
        if (this.layout == null) {
            this.layout = visit(prepared);
        }
        RunBuilder builder = new RunBuilder();
        for (TextRenderable renderable : this.layout) {
            if (renderable instanceof BakedSheetGlyph.GlyphInstance glyph && glyph.style().isBold()) {
                this.bold = true;
                TextRenderable baked = bakeBold ? GlyphCache.bold(glyph) : null;
                renderable = baked == null ? renderable : baked;
            }
            builder.add(renderable);
        }
        return builder.build();
    }

    private record Element(Matrix3x2fc pose, Run run, @Nullable ScreenRectangle scissorArea) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer vertexConsumer) {
            this.run.build(this.pose, vertexConsumer);
        }

        @Override
        //? if >=26.4 {
        public GuiPipeline pipeline() {
        //?} else {
        /*public RenderPipeline pipeline() {
        *///?}
            return this.run.pipeline;
        }

        @Override
        public TextureSetup textureSetup() {
            return this.run.setup();
        }

        @Override
        public @Nullable ScreenRectangle bounds() {
            return null;
        }
    }

    static final class RunBuilder {
        private final List<Run> runs = new ArrayList<>(2);
        private List<TextRenderable> glyphs;
        //? if >=26.4 {
        private GuiPipeline pipeline;
        //?} else {
        /*private RenderPipeline pipeline;
        *///?}
        private GpuTextureView view;

        void add(TextRenderable renderable) {
            var targetPipeline = renderable.guiPipeline();
            GpuTextureView targetView = renderable.textureView();
            if (this.glyphs == null || targetPipeline != this.pipeline || targetView != this.view) {
                this.endRun();
                this.glyphs = new ArrayList<>();
                this.pipeline = targetPipeline;
                this.view = targetView;
            }
            this.glyphs.add(renderable);
        }

        void addRun(Run run) {
            this.endRun();
            this.runs.add(run);
        }

        void endRun() {
            if (this.glyphs != null) {
                this.runs.add(new Run(this.glyphs, this.pipeline, this.view));
                this.glyphs = null;
            }
        }

        Run[] build() {
            this.endRun();
            return this.runs.toArray(Run[]::new);
        }
    }

    public static final class Run {
        private static final ByteBufferBuilder SCRATCH = new ByteBufferBuilder(1 << 16);
        private static final MemoryStack STACK = MemoryStack.create();

        private final List<TextRenderable> glyphs;
        //? if >=26.4 {
        final GuiPipeline pipeline;
        //?} else {
        /*final RenderPipeline pipeline;
        *///?}
        final GpuTextureView view;
        private TextureSetup setup;

        private @Nullable ByteBuffer mesh;
        private int vertexCount;
        private int epoch;
        private int uses;
        private int strikes;
        private int frame;
        private final Matrix3x2f meshPose = new Matrix3x2f();
        private final Matrix3x2f lastPose = new Matrix3x2f().zero();
        private boolean dynamic;

        //? if >=26.4 {
        public Run(List<TextRenderable> glyphs, GuiPipeline pipeline, GpuTextureView view) {
        //?} else {
        /*public Run(List<TextRenderable> glyphs, RenderPipeline pipeline, GpuTextureView view) {
        *///?}
            this.glyphs = List.copyOf(glyphs);
            this.pipeline = pipeline;
            this.view = view;
        }

        public List<TextRenderable> glyphs() {
            return this.glyphs;
        }

        Run copy() {
            return new Run(this.glyphs, this.pipeline, this.view);
        }

        TextureSetup setup() {
            if (this.setup == null || this.setup.texure2() != Minecraft.getInstance().gameRenderer.lightmap()) {
                this.setup = TextureSetup.singleTextureWithLightmap(this.view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            }
            return this.setup;
        }

        void build(Matrix3x2fc pose, VertexConsumer out) {
            if (this.dynamic || !SodiumMeshWriter.isAvailable() || !SodiumMeshWriter.canWrite(out) || !this.meshReady(pose)) {
                this.render(pose, out, this.glyphs.size());
                return;
            }
            SodiumMeshWriter.write(out, this.mesh, this.vertexCount, this.format(), STACK);
        }

        private boolean meshReady(Matrix3x2fc pose) {
            boolean again = this.frame == TextEngine.frames;
            this.frame = TextEngine.frames;
            if (this.mesh != null && this.epoch == TextEngine.epoch && this.meshPose.equals(pose)) {
                if (!this.shouldProbe() || this.probeMatches(pose)) {
                    return true;
                }
                if (++this.strikes >= 2) {
                    return this.giveUp();
                }
            } else if (again && !this.lastPose.equals(pose)) {
                return this.giveUp();
            } else {
                boolean stable = this.lastPose.equals(pose);
                this.lastPose.set(pose);
                if (!stable) {
                    return false;
                }
            }
            return this.captureMesh(pose);
        }

        private boolean shouldProbe() {
            int use = ++this.uses;
            return (use & (use - 1)) == 0 || (use & 63) == 0;
        }

        private boolean probeMatches(Matrix3x2fc pose) {
            try (MeshData probe = this.capture(pose, 1)) {
                if (probe == null || (probe.vertexBuffer().remaining() <= this.mesh.limit()
                    && probe.vertexBuffer().equals(this.mesh.duplicate().limit(probe.vertexBuffer().remaining())))) {
                    this.strikes = 0;
                    return true;
                }
            }
            return false;
        }

        private boolean captureMesh(Matrix3x2fc pose) {
            try (MeshData built = this.capture(pose, this.glyphs.size())) {
                if (built == null) {
                    return false;
                }
                ByteBuffer fresh = built.vertexBuffer();
                if (this.mesh == null || this.mesh.capacity() < fresh.remaining()) {
                    this.mesh = ByteBuffer.allocateDirect(fresh.remaining()).order(ByteOrder.nativeOrder());
                }
                this.mesh.clear().put(fresh.duplicate()).flip();
                this.vertexCount = built.drawState().vertexCount();
                this.meshPose.set(pose);
                this.epoch = TextEngine.epoch;
                this.uses = 0;
                return true;
            }
        }

        private boolean giveUp() {
            this.dynamic = true;
            this.mesh = null;
            return false;
        }

        private @Nullable MeshData capture(Matrix3x2fc pose, int count) {
            BufferBuilder capture = new BufferBuilder(SCRATCH, this.raw().getPrimitiveTopology(), this.format());
            this.render(pose, capture, count);
            return capture.build();
        }

        private void render(Matrix3x2fc pose, VertexConsumer out, int count) {
            Matrix4f matrix = new Matrix4f().mul(pose);
            for (int i = 0; i < count; i++) {
                this.glyphs.get(i).render(matrix, out, 15728880, true);
            }
        }

        private RenderPipeline raw() {
            //? if >=26.4 {
            return this.pipeline.pipeline();
            //?} else {
            /*return this.pipeline;
            *///?}
        }

        private VertexFormat format() {
            return this.raw().getVertexFormatBinding(0);
        }
    }
}
