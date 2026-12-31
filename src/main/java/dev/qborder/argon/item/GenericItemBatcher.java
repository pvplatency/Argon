package dev.qborder.argon.item;

//? if >=26.3 {
import com.mojang.renderpearl.api.commands.RenderPass;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.cfg.ArgonLog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Vector3f;

public final class GenericItemBatcher {
    private static final int MAX_MESHES = 256;
    private static final long MAX_MESH_BYTES = 64L * 1024L * 1024L;
    private static final int MAX_INSTANCES_PER_BATCH = 65536;
    private static final int EVICT_AFTER_FRAMES = 300;
    private static final Vector3f ZERO = new Vector3f();

    private static final Map<MeshKey, ItemMeshBatch> MESHES = new HashMap<>();
    private static final List<ItemMeshBatch> ACTIVE_BATCHES = new ArrayList<>(32);
    private static final List<ItemFeatureRenderer.Submit> FALLBACKS = new ArrayList<>(64);
    private static final LookupKey LOOKUP = new LookupKey();

    private static Object activeOwner;
    private static Object activeDispatcher;
    private static Object currentPrepareDispatcher;
    private static boolean frameStarted;
    private static boolean frameUploaded;
    private static boolean active;
    private static boolean failed;
    private static int firstGroup = -1;
    private static int groupCounter;
    private static int frame;
    private static long meshBytes;
    private static int instances;
    private static ItemPipeline.Prepared prepared;

    private static List<BakedQuad> lastQuads;
    private static int[] lastTints;
    private static ItemStackRenderState.FoilType lastFoil;
    private static ItemMeshBatch lastBatch;

    private static int devFrames;
    private static int devInstances;
    private static int devDraws;

    private GenericItemBatcher() {
    }

    private static final class LookupKey {
        List<BakedQuad> quads;
        int[] tints;
        ItemStackRenderState.FoilType foil;

        void set(List<BakedQuad> quads, int[] tints, ItemStackRenderState.FoilType foil) {
            this.quads = quads;
            this.tints = tints;
            this.foil = foil;
        }

        @Override
        public boolean equals(Object o) {
            if (o instanceof MeshKey k) {
                return this.foil == k.foil && Arrays.equals(this.tints, k.tints) && this.quads.equals(k.quads);
            }
            if (o instanceof LookupKey k) {
                return this.foil == k.foil && Arrays.equals(this.tints, k.tints) && this.quads.equals(k.quads);
            }
            return false;
        }

        @Override
        public int hashCode() {
            int h = this.quads.hashCode();
            h = 31 * h + Arrays.hashCode(this.tints);
            h = 31 * h + (this.foil != null ? this.foil.hashCode() : 0);
            return h;
        }
    }

    private static final class MeshKey {
        final List<BakedQuad> quads;
        final int[] tints;
        final ItemStackRenderState.FoilType foil;
        final int hash;

        MeshKey(List<BakedQuad> quads, int[] tints, ItemStackRenderState.FoilType foil) {
            this.quads = List.copyOf(quads);
            this.tints = tints.length == 0 ? tints : tints.clone();
            this.foil = foil;
            int h = this.quads.hashCode();
            h = 31 * h + Arrays.hashCode(this.tints);
            h = 31 * h + (this.foil != null ? this.foil.hashCode() : 0);
            this.hash = h;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o instanceof MeshKey k) {
                return this.hash == k.hash && this.foil == k.foil && Arrays.equals(this.tints, k.tints) && this.quads.equals(k.quads);
            }
            if (o instanceof LookupKey k) {
                return this.foil == k.foil && Arrays.equals(this.tints, k.tints) && this.quads.equals(k.quads);
            }
            return false;
        }

        @Override
        public int hashCode() {
            return this.hash;
        }
    }

    public static Object enterPrepare(Object dispatcher) {
        Object prev = currentPrepareDispatcher;
        currentPrepareDispatcher = dispatcher;
        return prev;
    }

    public static void exitPrepare(Object prevDispatcher) {
        currentPrepareDispatcher = prevDispatcher;
    }

    public static List<ItemFeatureRenderer.Submit> collectGroup(Object owner, List<ItemFeatureRenderer.Submit> submits) {
        if (!ItemRenderConfig.isActive() || failed) {
            return submits;
        }
        if (activeOwner == null) {
            activeOwner = owner;
            activeDispatcher = currentPrepareDispatcher;
        } else if (activeOwner != owner) {
            return submits;
        }
        if (frameUploaded) {
            return submits;
        }
        if (!frameStarted) {
            frameStarted = true;
            beginFrame();
        }
        int group = groupCounter++;
        if (!active) {
            return submits;
        }

        int size = submits.size();
        if (size == 0) {
            return submits;
        }
        boolean anyBatched = false;
        FALLBACKS.clear();
        for (int i = 0; i < size; i++) {
            ItemFeatureRenderer.Submit submit = submits.get(i);
            if (stageSubmit(submit)) {
                anyBatched = true;
                if (firstGroup < 0) {
                    firstGroup = group;
                }
            } else {
                FALLBACKS.add(submit);
            }
        }
        return anyBatched ? FALLBACKS : submits;
    }

    private static void beginFrame() {
        groupCounter = 0;
        firstGroup = -1;
        instances = 0;
        prepared = null;
        lastQuads = null;
        lastTints = null;
        lastFoil = null;
        lastBatch = null;
        active = ItemRenderConfig.isActive()
            && !failed
            && RenderSystem.getProjectionMatrixBuffer() != null
            && RenderSystem.getShaderFog() != null
            && ItemPipeline.ensureCompiled();
        frame = Minecraft.getInstance().gui.hud.getGuiTicks();

        Iterator<ItemMeshBatch> it = MESHES.values().iterator();
        while (it.hasNext()) {
            ItemMeshBatch batch = it.next();
            batch.count = 0;
            if (frame - batch.lastFrame > EVICT_AFTER_FRAMES) {
                meshBytes -= batch.meshBytes;
                batch.close();
                it.remove();
            }
        }
    }

    private static boolean stageSubmit(ItemFeatureRenderer.Submit submit) {
        if (submit.outlineColor() != 0
            || submit.overlayCoords() != OverlayTexture.NO_OVERLAY
            || submit.foilType() == ItemStackRenderState.FoilType.SPECIAL) {
            return false;
        }
        List<BakedQuad> quads = submit.quads();
        if (quads.isEmpty() || hasTranslucentQuad(quads)) {
            return false;
        }
        int[] tints = submit.tintLayers();
        ItemStackRenderState.FoilType foil = submit.foilType();

        ItemMeshBatch batch = null;
        if (lastBatch != null && !lastBatch.closed && foil == lastFoil && quads == lastQuads && tints == lastTints) {
            batch = lastBatch;
        } else {
            LOOKUP.set(quads, tints, foil);
            batch = MESHES.get(LOOKUP);
            LOOKUP.set(null, null, null);
            if (batch == null) {
                if (MESHES.size() >= MAX_MESHES || meshBytes >= MAX_MESH_BYTES) {
                    return false;
                }
                try {
                    batch = new ItemMeshBatch(submit);
                    MESHES.put(new MeshKey(quads, tints, foil), batch);
                    meshBytes += batch.meshBytes;
                } catch (RuntimeException e) {
                    return false;
                }
            }
            lastQuads = quads;
            lastTints = tints;
            lastFoil = foil;
            lastBatch = batch;
        }

        if (batch.count >= MAX_INSTANCES_PER_BATCH) {
            return false;
        }
        batch.addGeneric(
            submit.pose().pose(),
            submit.pose().normal(),
            0.0F,
            0.0F,
            false,
            submit.lightCoords(),
            false,
            0.0F,
            0.0F,
            0.0F
        );
        batch.lastFrame = frame;
        instances++;
        return true;
    }

    private static boolean hasTranslucentQuad(List<BakedQuad> quads) {
        for (int i = 0, n = quads.size(); i < n; i++) {
            if (quads.get(i).materialInfo().itemRenderType().hasBlending()) {
                return true;
            }
        }
        return false;
    }

    public static void finishPrepare(Object dispatcher) {
        if (!frameStarted || dispatcher != activeDispatcher) {
            return;
        }
        frameUploaded = true;
        prepared = null;
        if (!active || instances == 0) {
            return;
        }
        ACTIVE_BATCHES.clear();
        for (ItemMeshBatch batch : MESHES.values()) {
            if (batch.count > 0) {
                ACTIVE_BATCHES.add(batch);
            }
        }
        if (!ACTIVE_BATCHES.isEmpty()) {
            prepared = ItemPipeline.prepare(ItemPipeline.Kind.GENERIC, ACTIVE_BATCHES, RenderSystem.getModelViewStack(), ZERO, 0.0F);
        }
    }

    public static boolean hasBatchesForGroup(Object owner, int groupIndex) {
        return owner == activeOwner && groupIndex == firstGroup && prepared != null;
    }

    //? if =26.2 {
    /*public static void executeGroupStandalone(Object owner, int groupIndex) {
        if (!hasBatchesForGroup(owner, groupIndex)) {
            return;
        }
        int draws = ItemPipeline.drawStandalone(prepared);
        prepared = null;
        if (ArgonLog.isDevEnabled()) {
            devInstances += instances;
            devDraws += draws;
        }
    }
    *///?} else {
    public static void executeGroup(Object owner, int groupIndex, RenderPass pass) {
        if (!hasBatchesForGroup(owner, groupIndex) || pass == null) {
            return;
        }
        int draws = ItemPipeline.draw(pass, prepared);
        prepared = null;
        if (ArgonLog.isDevEnabled()) {
            devInstances += instances;
            devDraws += draws;
        }
    }
    //?}

    public static void finishExecute(Object owner) {
        if (owner != activeOwner) {
            return;
        }
        ACTIVE_BATCHES.clear();
        FALLBACKS.clear();
        prepared = null;
        frameStarted = false;
        frameUploaded = false;
        activeOwner = null;
        activeDispatcher = null;
        firstGroup = -1;
        groupCounter = 0;

        if (ArgonLog.isDevEnabled()) {
            devFrames++;
            if (devFrames >= 120) {
                ArgonLog.dev("items generic inst={} draws={} cached={}", devInstances / devFrames, devDraws / devFrames, MESHES.size());
                devFrames = 0;
                devInstances = 0;
                devDraws = 0;
            }
        }
    }

    public static void invalidate() {
        for (ItemMeshBatch batch : MESHES.values()) {
            batch.close();
        }
        MESHES.clear();
        ACTIVE_BATCHES.clear();
        FALLBACKS.clear();
        meshBytes = 0L;
        prepared = null;
        active = false;
        failed = false;
        frameStarted = false;
        frameUploaded = false;
        activeOwner = null;
        activeDispatcher = null;
        firstGroup = -1;
        groupCounter = 0;
        lastQuads = null;
        lastTints = null;
        lastFoil = null;
        lastBatch = null;
    }

    public static void close() {
        invalidate();
        ItemPipeline.close();
    }
}
