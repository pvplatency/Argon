package dev.qborder.argon.entity;

//? if =26.2 {
/*import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
*///?} else if =26.3 {
/*import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
*///?} else {
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.cfg.ArgonLog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class EntityInstancedRenderer {
    private static final EntityBatchBuffer BUFFER = new EntityBatchBuffer();
    private static final EntityBoneExtractor BONE_EXTRACTOR = new EntityBoneExtractor(64);
    private static final List<List<Batch>> GROUPS = new ArrayList<>();
    private static final int INITIAL_TABLE_CAP = 128;
    private static final List<ModelFeatureRenderer.Submit<?>> FALLBACKS = new ArrayList<>(128);
    private static final List<Bucket> BUCKETS = new ArrayList<>(64);
    private static final List<List<Batch>> BATCH_LIST_POOL = new ArrayList<>(16);
    private static final List<Batch> BATCH_POOL = new ArrayList<>(64);

    private static int tableCap = INITIAL_TABLE_CAP;
    private static int tableMask = INITIAL_TABLE_CAP - 1;
    private static int bucketStamp = 1;
    private static int[] slotStamp = new int[INITIAL_TABLE_CAP];
    private static EntityMeshData[] slotMesh = new EntityMeshData[INITIAL_TABLE_CAP];
    private static RenderType[] slotRt = new RenderType[INITIAL_TABLE_CAP];
    private static EntityInstancedPipelines.Variant[] slotVariant = new EntityInstancedPipelines.Variant[INITIAL_TABLE_CAP];
    private static int[] slotBucket = new int[INITIAL_TABLE_CAP];

    private static boolean frameStarted = false;
    private static boolean frameUploaded = false;
    private static Object activeOwner = null;
    private static Object activeDispatcher = null;
    private static Object currentPrepareDispatcher = null;
    private static int devFrames = 0;
    private static int devBatched = 0;
    private static int devFallback = 0;
    private static int devDraws = 0;
    private static int devChunks = 0;
    private static long devPrepNs = 0L;
    private static long devUploadNs = 0L;

    private EntityInstancedRenderer() {
    }

    public static final class Batch {
        public EntityMeshData mesh;
        public PreparedRenderType renderType;
        public EntityInstancedPipelines.Variant variant;
        public int chunkIndex;
        public int instanceCount;

        void set(
            EntityMeshData mesh,
            PreparedRenderType renderType,
            EntityInstancedPipelines.Variant variant,
            int chunkIndex,
            int instanceCount
        ) {
            this.mesh = mesh;
            this.renderType = renderType;
            this.variant = variant;
            this.chunkIndex = chunkIndex;
            this.instanceCount = instanceCount;
        }
    }

    private static int hashBucket(EntityMeshData mesh, RenderType rt, EntityInstancedPipelines.Variant variant) {
        int h = System.identityHashCode(mesh) * 0x9e3779b9
            ^ (System.identityHashCode(rt) * 0x85ebca6b)
            ^ (variant.ordinal() * 0xc2b2ae35);
        return h ^ (h >>> 16);
    }

    private static void growTable(int bucketUsed) {
        int nextCap = tableCap << 1;
        int nextMask = nextCap - 1;
        int[] nextStamp = new int[nextCap];
        EntityMeshData[] nextMesh = new EntityMeshData[nextCap];
        RenderType[] nextRt = new RenderType[nextCap];
        EntityInstancedPipelines.Variant[] nextVariant = new EntityInstancedPipelines.Variant[nextCap];
        int[] nextBucket = new int[nextCap];
        int stamp = bucketStamp;

        for (int b = 0; b < bucketUsed; b++) {
            Bucket bucket = BUCKETS.get(b);
            int idx = hashBucket(bucket.flattened.mesh, bucket.renderType, bucket.variant) & nextMask;
            while (nextStamp[idx] == stamp) {
                idx = (idx + 1) & nextMask;
            }
            nextStamp[idx] = stamp;
            nextMesh[idx] = bucket.flattened.mesh;
            nextRt[idx] = bucket.renderType;
            nextVariant[idx] = bucket.variant;
            nextBucket[idx] = b;
        }

        tableCap = nextCap;
        tableMask = nextMask;
        slotStamp = nextStamp;
        slotMesh = nextMesh;
        slotRt = nextRt;
        slotVariant = nextVariant;
        slotBucket = nextBucket;
    }

    private static final class Bucket {
        EntityMeshCache.FlattenedModel flattened;
        RenderType renderType;
        EntityInstancedPipelines.Variant variant;
        final List<ModelFeatureRenderer.Submit<?>> submits = new ArrayList<>(64);

        void reset(
            EntityMeshCache.FlattenedModel flattened,
            RenderType renderType,
            EntityInstancedPipelines.Variant variant
        ) {
            this.flattened = flattened;
            this.renderType = renderType;
            this.variant = variant;
            this.submits.clear();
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

    public static List<ModelFeatureRenderer.Submit<?>> prepareGroup(Object owner, List<ModelFeatureRenderer.Submit<?>> submits) {
        if (activeOwner == null) {
            activeOwner = owner;
            activeDispatcher = currentPrepareDispatcher;
        } else if (activeOwner != owner) {
            return submits;
        }
        if (frameUploaded) {
            return submits;
        }

        int size = submits.size();
        if (!EntityRenderConfig.isActive() || size < EntityRenderConfig.minBatchSize) {
            GROUPS.add(Collections.emptyList());
            return submits;
        }

        boolean dev = ArgonLog.isDevEnabled();
        long t0 = dev ? System.nanoTime() : 0L;

        if (!frameStarted) {
            frameStarted = true;
            activeOwner = owner;
            activeDispatcher = currentPrepareDispatcher;
            BUFFER.beginFrame(EntityMeshCache.gpuGeneration());
        }

        FALLBACKS.clear();
        bucketStamp++;
        if (bucketStamp == 0) {
            bucketStamp = 1;
            Arrays.fill(slotStamp, 0);
        }
        int stamp = bucketStamp;
        int bucketUsed = 0;

        Model<?> lastModel = null;
        RenderType lastRenderType = null;
        EntityMeshCache.FlattenedModel lastFlattened = null;
        EntityInstancedPipelines.Variant lastVariant = null;
        Bucket lastBucket = null;

        for (int i = 0; i < size; i++) {
            ModelFeatureRenderer.Submit<?> submit = submits.get(i);
            if (!isEligible(submit)) {
                FALLBACKS.add(submit);
                continue;
            }

            RenderType rt = submit.renderType();
            Model<?> model = submit.model();
            if (rt == lastRenderType && model == lastModel && lastBucket != null) {
                lastBucket.submits.add(submit);
                continue;
            }

            EntityInstancedPipelines.Variant variant = rt == lastRenderType
                ? lastVariant
                : EntityInstancedPipelines.classify(rt);
            if (variant == null) {
                lastRenderType = rt;
                lastVariant = null;
                lastModel = null;
                lastBucket = null;
                FALLBACKS.add(submit);
                continue;
            }

            EntityMeshCache.FlattenedModel flattened = model == lastModel
                ? lastFlattened
                : EntityMeshCache.getOrFlatten(model);
            if (flattened == null) {
                FALLBACKS.add(submit);
                continue;
            }

            EntityMeshData meshKey = flattened.mesh;
            int idx = hashBucket(meshKey, rt, variant) & tableMask;
            Bucket bucket = null;
            while (slotStamp[idx] == stamp) {
                if (slotMesh[idx] == meshKey && slotRt[idx] == rt && slotVariant[idx] == variant) {
                    bucket = BUCKETS.get(slotBucket[idx]);
                    break;
                }
                idx = (idx + 1) & tableMask;
            }
            if (bucket == null) {
                int bIdx = bucketUsed;
                if (bIdx < BUCKETS.size()) {
                    bucket = BUCKETS.get(bIdx);
                    bucket.reset(flattened, rt, variant);
                } else {
                    bucket = new Bucket();
                    bucket.reset(flattened, rt, variant);
                    BUCKETS.add(bucket);
                }
                bucketUsed++;
                slotStamp[idx] = stamp;
                slotMesh[idx] = meshKey;
                slotRt[idx] = rt;
                slotVariant[idx] = variant;
                slotBucket[idx] = bIdx;
                if (bucketUsed * 2 >= tableCap) {
                    growTable(bucketUsed);
                }
            }
            bucket.submits.add(submit);

            lastModel = model;
            lastRenderType = rt;
            lastFlattened = flattened;
            lastVariant = variant;
            lastBucket = bucket;
        }

        int minBatch = EntityRenderConfig.minBatchSize;
        List<Batch> batches = null;

        for (int b = 0; b < bucketUsed; b++) {
            Bucket bucket = BUCKETS.get(b);
            List<ModelFeatureRenderer.Submit<?>> list = bucket.submits;
            int listSize = list.size();
            if (listSize < minBatch) {
                FALLBACKS.addAll(list);
                list.clear();
                continue;
            }

            EntityMeshData mesh = bucket.flattened.mesh;
            int boneCount = mesh.boneCount;
            int perChunk = EntityBatchBuffer.maxInstancesForBones(boneCount);
            if (perChunk <= 0 || !BUFFER.stageMesh(mesh)) {
                FALLBACKS.addAll(list);
                list.clear();
                continue;
            }

            PreparedRenderType preparedRt = bucket.renderType.prepare();
            int offset = 0;
            while (offset < listSize) {
                int count = Math.min(perChunk, listSize - offset);
                int chunkIdx = BUFFER.beginChunk(boneCount);
                for (int i = 0; i < count; i++) {
                    ModelFeatureRenderer.Submit<?> submit = list.get(offset + i);
                    extractSubmit(submit, bucket.flattened, chunkIdx, i, boneCount);
                }
                if (batches == null) {
                    batches = acquireBatchList();
                }
                Batch batch = acquireBatch();
                batch.set(mesh, preparedRt, bucket.variant, chunkIdx, count);
                batches.add(batch);
                offset += count;
                if (dev) {
                    devBatched += count;
                    devChunks++;
                }
            }
            list.clear();
        }

        if (dev) {
            devPrepNs += System.nanoTime() - t0;
            devFallback += FALLBACKS.size();
        }

        GROUPS.add(batches == null ? Collections.emptyList() : batches);
        return FALLBACKS;
    }

    public static void finishPrepare(Object dispatcher) {
        if (!frameStarted || activeOwner == null || dispatcher != activeDispatcher) {
            return;
        }
        boolean dev = ArgonLog.isDevEnabled();
        long t0 = dev ? System.nanoTime() : 0L;
        BUFFER.finishPrepare();
        frameUploaded = true;
        if (dev) {
            devUploadNs += System.nanoTime() - t0;
        }
    }

    private static List<Batch> acquireBatchList() {
        int last = BATCH_LIST_POOL.size() - 1;
        if (last >= 0) {
            List<Batch> list = BATCH_LIST_POOL.remove(last);
            list.clear();
            return list;
        }
        return new ArrayList<>(16);
    }

    private static Batch acquireBatch() {
        int last = BATCH_POOL.size() - 1;
        if (last >= 0) {
            return BATCH_POOL.remove(last);
        }
        return new Batch();
    }

    @SuppressWarnings("unchecked")
    private static <S> void extractSubmit(
        ModelFeatureRenderer.Submit<S> submit,
        EntityMeshCache.FlattenedModel flattened,
        int chunkIdx,
        int instanceInChunk,
        int boneCount
    ) {
        long boneAddr = BUFFER.writeInstanceHeader(
            chunkIdx,
            instanceInChunk,
            boneCount,
            submit.tintedColor(),
            submit.lightCoords(),
            submit.overlayCoords()
        );
        BONE_EXTRACTOR.extractAffineToAddress(flattened, submit.model(), submit.state(), submit.pose().pose(), boneAddr);
    }

    private static boolean isEligible(ModelFeatureRenderer.Submit<?> submit) {
        if (submit.sheetedDecalPose() != null) {
            return false;
        }
        //? if =26.2 {
        /*return submit.sprite() == null;
        *///?} else {
        return submit.uvMapping() == null;
        //?}
    }

    public static boolean hasBatchesForGroup(Object owner, int groupIndex) {
        if (owner != activeOwner || groupIndex < 0 || groupIndex >= GROUPS.size()) {
            return false;
        }
        return !GROUPS.get(groupIndex).isEmpty();
    }

    //? if =26.2 {
    /*public static void executeGroupStandalone(int groupIndex) {
        if (groupIndex < 0 || groupIndex >= GROUPS.size()) {
            return;
        }
        List<Batch> batches = GROUPS.get(groupIndex);
        if (batches.isEmpty() || !BUFFER.isReady()) {
            return;
        }
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTextureView colorTexture = RenderSystem.outputColorTextureOverride != null
            ? RenderSystem.outputColorTextureOverride
            : target.getColorTextureView();
        GpuTextureView depthTexture = target.useDepth
            ? (RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView())
            : null;
        try (RenderPass renderPass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Argon Instanced Entities", colorTexture, Optional.empty(), depthTexture, OptionalDouble.empty())) {
            executeGroup(groupIndex, renderPass);
        }
    }
    *///?}

    private static boolean pipelineErrorLogged = false;

    public static void executeGroup(int groupIndex, RenderPass renderPass) {
        if (groupIndex < 0 || groupIndex >= GROUPS.size()) {
            return;
        }
        List<Batch> batches = GROUPS.get(groupIndex);
        if (batches.isEmpty() || !BUFFER.isReady()) {
            return;
        }

        renderPass.pushDebugGroup(() -> "Argon Instanced Entities");
        try {
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setVertexBuffer(0, BUFFER.meshVertexBuffer().slice());
            renderPass.setIndexBuffer(BUFFER.meshIndexBuffer(), BUFFER.indexType());

            EntityInstancedPipelines.Variant boundVariant = null;
            PreparedRenderType boundRt = null;
            boolean dev = ArgonLog.isDevEnabled();

            for (int i = 0; i < batches.size(); i++) {
                Batch batch = batches.get(i);
                if (batch.variant != boundVariant) {
                    RenderPipeline pipeline = EntityInstancedPipelines.pipeline(batch.variant);
                    //? if =26.2 {
                    /*renderPass.setPipeline(pipeline);
                    *///?} else if =26.3 {
                    /*var compiled = RenderSystem.getCompiledPipelineNullable(pipeline);
                    if (compiled == null) {
                        if (!pipelineErrorLogged) {
                            pipelineErrorLogged = true;
                            ArgonLog.warn("failed to compile instanced entity pipeline {}", pipeline.getLocation());
                        }
                        return;
                    }
                    renderPass.setPipeline(compiled);
                    *///?} else {
                    var compiled = RenderSystem.getCompiledPipelineNullable(pipeline, renderPass.activeSubpass());
                    if (compiled == null) {
                        if (!pipelineErrorLogged) {
                            pipelineErrorLogged = true;
                            ArgonLog.warn("failed to compile instanced entity pipeline {}", pipeline.getLocation());
                        }
                        return;
                    }
                    renderPass.setPipeline(compiled);
                    //?}
                    boundVariant = batch.variant;
                    boundRt = null;
                }
                if (batch.renderType != boundRt) {
                    renderPass.setUniform("DynamicTransforms", batch.renderType.dynamicTransforms());
                    for (PreparedRenderType.Texture texture : batch.renderType.textures()) {
                        //? if =26.2 {
                        /*renderPass.bindTexture(texture.name(), texture.textureView(), texture.sampler());
                        *///?} else {
                        renderPass.setUniform(texture.name(), texture.textureView(), texture.sampler());
                        //?}
                    }
                    boundRt = batch.renderType;
                }

                GpuBufferSlice ubo = BUFFER.chunkSlice(batch.chunkIndex);
                if (ubo == null) {
                    continue;
                }
                renderPass.setUniform("ArgonEntityData", ubo);
                renderPass.drawIndexed(batch.mesh.indexCount, batch.instanceCount, batch.mesh.firstIndex, batch.mesh.firstVertex, 0);
                if (dev) {
                    devDraws++;
                }
            }
        } finally {
            renderPass.popDebugGroup();
        }
    }

    public static void finishExecute(Object owner) {
        if (owner != activeOwner) {
            return;
        }
        finishExecuteInternal();
    }

    private static void finishExecuteInternal() {
        for (int i = 0; i < GROUPS.size(); i++) {
            List<Batch> list = GROUPS.get(i);
            if (!list.isEmpty()) {
                for (int j = 0; j < list.size(); j++) {
                    Batch b = list.get(j);
                    b.mesh = null;
                    b.renderType = null;
                    b.variant = null;
                    BATCH_POOL.add(b);
                }
                list.clear();
                BATCH_LIST_POOL.add(list);
            }
        }
        GROUPS.clear();
        frameStarted = false;
        frameUploaded = false;
        activeOwner = null;
        activeDispatcher = null;
        BUFFER.resetFrame();

        if (ArgonLog.isDevEnabled()) {
            devFrames++;
            if (devFrames >= 120) {
                StringBuilder sb = new StringBuilder(192);
                sb.append("entities batched=").append(devBatched / devFrames)
                    .append(" fallback=").append(devFallback / devFrames)
                    .append(" draws=").append(devDraws / devFrames)
                    .append(" chunks=").append(devChunks / devFrames)
                    .append(" prep=").append(String.format("%.3f", (devPrepNs / (double) devFrames) / 1_000_000.0)).append("ms")
                    .append(" upload=").append(String.format("%.3f", (devUploadNs / (double) devFrames) / 1_000_000.0)).append("ms");
                EntityShadowCache.appendAndResetDevStats(devFrames, sb);
                EntityLightCache.appendAndResetDevStats(devFrames, sb);
                ArgonLog.dev("{}", sb.toString());
                devFrames = 0;
                devBatched = 0;
                devFallback = 0;
                devDraws = 0;
                devChunks = 0;
                devPrepNs = 0L;
                devUploadNs = 0L;
            }
        }
    }

    public static void onResourceReload() {
        pipelineErrorLogged = false;
        EntityMeshCache.invalidateMemory();
        EntityInstancedPipelines.invalidate();
    }

    public static void close() {
        finishExecuteInternal();
        currentPrepareDispatcher = null;
        FALLBACKS.clear();
        Arrays.fill(slotStamp, 0);
        Arrays.fill(slotMesh, null);
        Arrays.fill(slotRt, null);
        Arrays.fill(slotVariant, null);
        BUCKETS.clear();
        BATCH_POOL.clear();
        BATCH_LIST_POOL.clear();
        BUFFER.close();
        EntityInstancedPipelines.invalidate();
        EntityMeshCache.flushDiskSave();
    }
}
