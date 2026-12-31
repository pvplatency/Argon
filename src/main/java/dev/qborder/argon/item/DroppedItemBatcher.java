package dev.qborder.argon.item;

//? if >=26.3 {
import com.mojang.renderpearl.api.commands.RenderPass;
//?}
import com.mojang.blaze3d.systems.RenderSystem;
import dev.qborder.argon.cfg.ArgonLog;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemClusterRenderState;
import net.minecraft.client.renderer.item.CompositeModel;
import net.minecraft.client.renderer.item.ConditionalItemModel;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.SelectItemModel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class DroppedItemBatcher {
    private static final int MAX_INSTANCES_PER_BATCH = 65536;
    private static final int EVICT_AFTER_FRAMES = 300;
    private static final int BLOCK_DIRTY_MARGIN = 2;

    private static final Int2ObjectOpenHashMap<List<ItemMeshBatch>> BUCKETS = new Int2ObjectOpenHashMap<>();
    private static final IdentityHashMap<Class<?>, Boolean> DYNAMIC_FOIL_CLASS = new IdentityHashMap<>();
    private static final Set<Item> REJECTED_ITEMS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Long2IntOpenHashMap LIGHT_CELLS = new Long2IntOpenHashMap();
    private static final BlockPos.MutableBlockPos LIGHT_POS = new BlockPos.MutableBlockPos();
    private static final List<Entity> REMAINING = new ArrayList<>();
    private static final List<ItemEntity> UPDATE_QUEUE = new ArrayList<>();
    private static Set<ItemEntity> remainingItems = Collections.newSetFromMap(new IdentityHashMap<>());
    private static Set<ItemEntity> updateRemainingItems = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final List<ItemMeshBatch> PREP_BATCHES = new ArrayList<>();
    private static final Matrix4f VIS_MATRIX = new Matrix4f();
    private static final Matrix4f SCENE_MATRIX = new Matrix4f();

    private static ClientLevel level;
    private static Vec3 cameraPos = Vec3.ZERO;
    private static Vec3 sceneCamera = Vec3.ZERO;
    private static Entity sceneCameraEntity;
    private static Frustum frustum;
    private static float partialTick;
    private static float clock;
    private static int ticks;
    private static int frame;
    private static int generation;
    private static double originX;
    private static double originY;
    private static double originZ;

    private static ItemShadowBatch shadows;
    private static ItemPipeline.Prepared preparedItems;

    private static boolean active;
    private static boolean failed;
    private static boolean reused;
    private static boolean stationary;
    private static boolean sceneValid;
    private static boolean sceneShadows;
    private static boolean sceneSkip;
    private static boolean sceneTickStable;
    private static boolean updating;
    private static boolean updateStationary;
    private static boolean updateTickStable;
    private static boolean physics;
    private static boolean dedicated;

    private static int updateIndex;
    private static int updateInstances;
    private static int updateCollected;
    private static double updateDistanceMargin;
    private static long sceneFoilTick;
    private static long sceneTick;
    private static long builds;
    private static int sceneSkyDarken;
    private static int sceneRenderDistance;
    private static double sceneDistanceMargin;
    private static double sceneViewScale;
    private static double sceneEntityDistance;
    private static int sceneEntityCount;
    private static int sceneInstances;
    private static int sceneCollected;
    private static List<?> sceneEntities;

    private static boolean hasActiveBounds;
    private static double activeMinX;
    private static double activeMinY;
    private static double activeMinZ;
    private static double activeMaxX;
    private static double activeMaxY;
    private static double activeMaxZ;
    private static double updMinX;
    private static double updMinY;
    private static double updMinZ;
    private static double updMaxX;
    private static double updMaxY;
    private static double updMaxZ;

    public static volatile boolean sceneDirty = true;
    public static volatile boolean blockCacheDirty = true;

    private static int instances;
    private static int collected;
    private static int drawCalls;

    private DroppedItemBatcher() {
    }

    public static void markSceneDirty() {
        sceneDirty = true;
    }

    public static void markBlockDirty(int x, int y, int z) {
        if (!hasActiveBounds) {
            return;
        }
        if (x >= activeMinX - BLOCK_DIRTY_MARGIN && x <= activeMaxX + BLOCK_DIRTY_MARGIN
            && y >= activeMinY - BLOCK_DIRTY_MARGIN && y <= activeMaxY + BLOCK_DIRTY_MARGIN
            && z >= activeMinZ - BLOCK_DIRTY_MARGIN && z <= activeMaxZ + BLOCK_DIRTY_MARGIN) {
            sceneDirty = true;
            blockCacheDirty = true;
        }
    }

    public static void markChunkDirty(int chunkX, int chunkZ) {
        if (!hasActiveBounds) {
            return;
        }
        double minX = chunkX << 4;
        double maxX = minX + 16.0;
        double minZ = chunkZ << 4;
        double maxZ = minZ + 16.0;
        if (maxX >= activeMinX - BLOCK_DIRTY_MARGIN && minX <= activeMaxX + BLOCK_DIRTY_MARGIN
            && maxZ >= activeMinZ - BLOCK_DIRTY_MARGIN && minZ <= activeMaxZ + BLOCK_DIRTY_MARGIN) {
            sceneDirty = true;
            blockCacheDirty = true;
        }
    }

    public static void beginFrame(Camera camera, Frustum cullFrustum, float pt) {
        Minecraft mc = Minecraft.getInstance();
        boolean requested = ItemRenderConfig.isDroppedFastPathActive();
        boolean tumble = requested && ItemRenderConfig.tumblingDrops;
        if (physics != tumble || dedicated != requested) {
            clear();
            physics = tumble;
            dedicated = requested;
        }
        if (!dedicated || mc.level == null) {
            active = false;
            return;
        }

        Vec3 pos = camera.position();
        if (level != mc.level
            || Math.abs(pos.x - originX) > 1024.0
            || Math.abs(pos.y - originY) > 1024.0
            || Math.abs(pos.z - originZ) > 1024.0) {
            clear();
            level = mc.level;
            originX = Math.floor(pos.x / 256.0) * 256.0;
            originY = Math.floor(pos.y / 256.0) * 256.0;
            originZ = Math.floor(pos.z / 256.0) * 256.0;
        }

        cameraPos = pos;
        frustum = cullFrustum;
        camera.getViewRotationProjectionMatrix(VIS_MATRIX);
        partialTick = pt;
        ticks = (int) (level.getGameTime() % 24000L);
        clock = ticks + partialTick;
        frame++;
        instances = 0;
        collected = 0;
        drawCalls = 0;
        active = false;

        if (!failed && ItemRenderConfig.isActive()) {
            if (shadows == null) {
                if (!ItemPipeline.ensureCompiled()) {
                    failed = true;
                    ArgonLog.warn("item instancing pipelines failed to compile; keeping vanilla drops");
                    return;
                }
                shadows = new ItemShadowBatch();
                LIGHT_CELLS.defaultReturnValue(-1);
            }
            active = true;
        }

        boolean shadowOpt = mc.options.entityShadows().get();
        boolean skip = ItemRenderConfig.skipVisibilityChecks;
        if (updating && (!pos.equals(sceneCamera) || !VIS_MATRIX.equals(sceneMatrixOrCreate()))) {
            sceneDirty = true;
        }

        reused = active && skip == sceneSkip && sceneValid && stationary && !sceneDirty && !blockCacheDirty
            && (skip || (pos.equals(sceneCamera) && VIS_MATRIX.equals(SCENE_MATRIX)))
            && level.getSkyDarken() == sceneSkyDarken
            && mc.getCameraEntity() == sceneCameraEntity
            && (sceneTickStable || (level.getGameTime() == sceneTick && mc.gui.hud.getGuiTicks() == sceneFoilTick))
            && level.getGameTime() / 24000L == sceneTick / 24000L
            && sceneEntityCount == level.getEntityCount()
            && Entity.getViewScale() == sceneViewScale
            && mc.options.getEffectiveRenderDistance() == sceneRenderDistance
            && mc.options.entityDistanceScaling().get() == sceneEntityDistance
            && pos.distanceToSqr(sceneCamera) < sceneDistanceMargin * sceneDistanceMargin
            && shadowOpt == sceneShadows
            && !level.getChunkSource().getLightEngine().hasLightWork()
            && !updating;

        boolean retained = active && sceneValid;
        if (retained) {
            instances = sceneInstances;
            collected = sceneCollected;
        }
        if (blockCacheDirty) {
            LIGHT_CELLS.clear();
            LIGHT_CELLS.defaultReturnValue(-1);
            if (shadows != null) {
                shadows.receivers.clear();
            }
            blockCacheDirty = false;
        } else if (shadows != null && level.getSkyDarken() != sceneSkyDarken) {
            shadows.receivers.clear();
        }
        if (shadows != null) {
            shadows.count = retained ? shadows.retainedCount : 0;
            shadows.flushed = false;
        }
        for (List<ItemMeshBatch> bucket : BUCKETS.values()) {
            for (int i = 0, n = bucket.size(); i < n; i++) {
                ItemMeshBatch batch = bucket.get(i);
                batch.count = retained ? batch.retainedCount : 0;
                batch.flushed = false;
                if (!retained) {
                    batch.physicsMoving = false;
                }
                if (batch.count > 0 || (updating && batch.updateCount > 0)) {
                    batch.lastFrame = frame;
                }
            }
        }
    }

    private static Matrix4f sceneMatrixOrCreate() {
        return SCENE_MATRIX;
    }

    public static Iterable<Entity> collect(Iterable<Entity> entities) {
        if (!active || !dedicated) {
            return entities;
        }
        if ((entities instanceof List<?> || sceneEntities != null) && !entities.equals(sceneEntities)) {
            reused = false;
            updating = false;
            UPDATE_QUEUE.clear();
        }
        if (reused) {
            return REMAINING;
        }

        long start = System.nanoTime();
        long budgetNs = (long) (ItemRenderConfig.budgetMs * 1_000_000.0);
        Minecraft mc = Minecraft.getInstance();
        var dispatcher = mc.getEntityRenderDispatcher();
        boolean starting = !updating;
        boolean skip = updating ? sceneSkip : ItemRenderConfig.skipVisibilityChecks;
        boolean renderShadows = updating ? sceneShadows : mc.options.entityShadows().get();
        boolean rendererChecked = false;
        boolean standardRenderer = false;
        int updated = 0;

        if (starting) {
            sceneEntities = entities instanceof List<?> list ? list : null;
            updating = true;
            updateIndex = 0;
            updateInstances = 0;
            updateCollected = 0;
            updateStationary = true;
            updateTickStable = true;
            updateDistanceMargin = Double.POSITIVE_INFINITY;
            updMinX = Double.POSITIVE_INFINITY;
            updMinY = Double.POSITIVE_INFINITY;
            updMinZ = Double.POSITIVE_INFINITY;
            updMaxX = Double.NEGATIVE_INFINITY;
            updMaxY = Double.NEGATIVE_INFINITY;
            updMaxZ = Double.NEGATIVE_INFINITY;
            updateRemainingItems.clear();
            sceneDirty = false;
            for (Entity entity : entities) {
                if (entity instanceof ItemEntity item) {
                    UPDATE_QUEUE.add(item);
                }
            }
            sceneCamera = cameraPos;
            sceneCameraEntity = mc.getCameraEntity();
            SCENE_MATRIX.set(VIS_MATRIX);
            sceneViewScale = Entity.getViewScale();
            sceneRenderDistance = mc.options.getEffectiveRenderDistance();
            sceneEntityDistance = mc.options.entityDistanceScaling().get();
            sceneSkyDarken = level.getSkyDarken();
            sceneTick = level.getGameTime();
            sceneFoilTick = mc.gui.hud.getGuiTicks();
            sceneEntityCount = level.getEntityCount();
            sceneShadows = renderShadows;
            sceneSkip = skip;
        }

        for (List<ItemMeshBatch> bucket : BUCKETS.values()) {
            for (int i = 0, n = bucket.size(); i < n; i++) {
                ItemMeshBatch batch = bucket.get(i);
                if (starting) {
                    batch.updateCount = 0;
                }
                batch.swapUpdate();
                if (starting) {
                    batch.physicsMoving = false;
                }
            }
        }
        if (starting) {
            shadows.updateCount = 0;
        }
        shadows.swapUpdate();
        instances = updateInstances;
        collected = updateCollected;

        int qSize = UPDATE_QUEUE.size();
        while (updateIndex < qSize && (budgetNs == 0L || updated == 0 || System.nanoTime() - start < budgetNs)) {
            ItemEntity item = UPDATE_QUEUE.get(updateIndex++);
            updated++;
            boolean submitted = false;
            if (item.isRemoved()) {
                continue;
            }
            ItemBatchState.DropEntityAccess access = (ItemBatchState.DropEntityAccess) item;
            if (item.getClass() == ItemEntity.class && item != mc.getCameraEntity() && access.argon$dropEligible()) {
                if (!rendererChecked) {
                    standardRenderer = dispatcher.getRenderer(item).getClass() == ItemEntityRenderer.class;
                    rendererChecked = true;
                }
                if (!standardRenderer) {
                    updateRemainingItems.add(item);
                    updateStationary = false;
                    continue;
                }
                if (skip) {
                    double sz = item.getBoundingBox().getSize();
                    if (Double.isNaN(sz)) {
                        sz = 1.0;
                    }
                    updateDistanceMargin = Math.min(updateDistanceMargin, Math.abs(sz * 64.0 * Entity.getViewScale() - item.position().distanceTo(cameraPos)));
                }
                boolean visible;
                if (skip) {
                    visible = item.shouldRender(cameraPos.x, cameraPos.y, cameraPos.z);
                } else {
                    //? if =26.2 {
                    /*visible = dispatcher.shouldRender(item, frustum, cameraPos.x, cameraPos.y, cameraPos.z);
                    *///?} else {
                    visible = dispatcher.shouldRender(item, frustum, cameraPos.x, cameraPos.y, cameraPos.z, partialTick);
                    //?}
                }
                if (!visible) {
                    continue;
                }

                ItemStack stack = item.getItem();
                ItemBatchState.DropCache cache = access.argon$dropCache();
                int compStamp = stack.getComponents() instanceof ItemBatchState.ComponentStamp cs ? cs.argon$componentStamp() : 0;
                int guiTick = mc.gui.hud.getGuiTicks();
                boolean cachedFoil = ((Object) stack) instanceof ItemBatchState.FoilStamp fs ? fs.argon$cachedFoil(guiTick) : stack.hasFoil();
                if (cache.generation != generation
                    || cache.stack != stack
                    || cache.stamp != compStamp
                    || (cache.dynamicFoil && cache.foil != cachedFoil)
                    || (cache.batch != null && cache.batch.closed)) {
                    cache.generation = generation;
                    cache.stack = stack;
                    cache.stamp = compStamp;
                    cache.foil = cachedFoil;
                    cache.dynamicFoil = !stack.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)
                        && DYNAMIC_FOIL_CLASS.computeIfAbsent(stack.getItem().getClass(), type -> {
                            try {
                                return type.getMethod("isFoil", ItemStack.class).getDeclaringClass() != Item.class;
                            } catch (ReflectiveOperationException ignored) {
                                return true;
                            }
                        });
                    ItemStackRenderState state = new ItemStackRenderState();
                    mc.getItemModelResolver().updateForNonLiving(state, stack, ItemDisplayContext.GROUND, item);
                    var modelId = stack.get(DataComponents.ITEM_MODEL);
                    ItemModel model = modelId != null ? mc.getModelManager().getItemModel(modelId) : null;
                    Class<?> modelClass = model != null ? model.getClass() : null;
                    boolean supportedModel = modelClass == CuboidItemModelWrapper.class
                        || modelClass == SelectItemModel.class
                        || modelClass == ConditionalItemModel.class
                        || modelClass == CompositeModel.class;
                    cache.batch = supportedModel ? findOrCreate(stack, state) : null;
                }

                ItemMeshBatch batch = cache.batch;
                int copies = ItemClusterRenderState.getRenderedAmount(stack.getCount());
                if (batch != null && !batch.flushed && batch.count + copies <= MAX_INSTANCES_PER_BATCH) {
                    if (stack.getComponents() instanceof ItemBatchState.ComponentStamp cs) {
                        cs.argon$markItemTracked();
                    }
                    Vec3 probe = item.getLightProbePosition(partialTick);
                    LIGHT_POS.set(Mth.floor(probe.x), Mth.floor(probe.y), Mth.floor(probe.z));
                    long cell = LIGHT_POS.asLong();
                    int light = LIGHT_CELLS.get(cell);
                    if (light == -1) {
                        light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, LIGHT_POS), level.getBrightness(LightLayer.SKY, LIGHT_POS));
                        LIGHT_CELLS.put(cell, light);
                    }
                    if (access.argon$dropOnFire()) {
                        light = (light & 0xFFFF0000) | 240;
                    }
                    if (physics && cache.motionTick != level.getGameTime()) {
                        if (cache.motionTick != Long.MIN_VALUE) {
                            cache.roll = (cache.roll + cache.rate * Math.min(20L, level.getGameTime() - cache.motionTick)) % ((float) (Math.PI * 2.0));
                        }
                        double dx = item.getX() - item.xOld;
                        double dy = item.getY() - item.yOld;
                        double dz = item.getZ() - item.zOld;
                        double speedSq = dx * dx + dy * dy + dz * dz;
                        cache.rate = !item.onGround() && speedSq > 1.0E-8 ? (float) Math.min(0.8, Math.sqrt(speedSq) * 4.0) : 0.0F;
                        if (item.isInWater()) {
                            cache.rate *= 0.35F;
                        }
                        if (item.isInLava()) {
                            cache.rate *= 0.15F;
                        }
                        if (item.onGround() && !batch.gui3d) {
                            cache.roll = 0.0F;
                        }
                        cache.motionTick = level.getGameTime();
                    }

                    double ix = Mth.lerp(partialTick, item.xOld, item.getX());
                    double iy = Mth.lerp(partialTick, item.yOld, item.getY());
                    double iz = Mth.lerp(partialTick, item.zOld, item.getZ());
                    if (ix < updMinX) updMinX = ix;
                    if (iy < updMinY) updMinY = iy;
                    if (iz < updMinZ) updMinZ = iz;
                    if (ix > updMaxX) updMaxX = ix;
                    if (iy > updMaxY) updMaxY = iy;
                    if (iz > updMaxZ) updMaxZ = iz;

                    float jitterY = physics ? (((item.getId() * 0x9E3779B9) >>> 16) * (0.003F / 65535.0F)) : 0.0F;
                    batch.addDropped(
                        (float) (ix - originX),
                        (float) (iy - originY) + jitterY,
                        (float) (iz - originZ),
                        physics ? cache.roll : item.tickCount - (float) ticks,
                        physics ? -item.getYRot() * Mth.DEG_TO_RAD : item.bobOffs,
                        light,
                        true,
                        true,
                        copies,
                        cache.rate
                    );
                    batch.lastFrame = frame;
                    instances += copies;
                    collected++;
                    submitted = true;
                    cache.prevBuild = cache.sceneBuild;
                    cache.sceneBuild = builds + 1L;
                    updateTickStable &= !cache.dynamicFoil;
                    updateStationary &= item.xOld == item.getX()
                        && item.yOld == item.getY()
                        && item.zOld == item.getZ()
                        && (!physics || cache.rate == 0.0F);
                    if (renderShadows) {
                        shadows.add(item, partialTick, originX, originY, originZ);
                    }
                }
            }
            if (!submitted) {
                updateRemainingItems.add(item);
                updateStationary = false;
            }
        }

        updateInstances = instances;
        updateCollected = collected;
        updating = updateIndex < qSize;

        for (List<ItemMeshBatch> bucket : BUCKETS.values()) {
            for (int i = 0, n = bucket.size(); i < n; i++) {
                ItemMeshBatch batch = bucket.get(i);
                if (updating) {
                    batch.swapUpdate();
                } else {
                    batch.retainedCount = batch.count;
                }
                if (batch.count > 0 || batch.updateCount > 0) {
                    batch.lastFrame = frame;
                }
            }
        }
        if (updating) {
            shadows.swapUpdate();
            instances = sceneValid ? sceneInstances : 0;
            collected = sceneValid ? sceneCollected : 0;
        } else {
            shadows.retainedCount = shadows.count;
            builds++;
            sceneValid = true;
            stationary = updateStationary;
            sceneTickStable = updateTickStable;
            sceneDistanceMargin = updateDistanceMargin;
            sceneInstances = instances;
            sceneCollected = collected;
            hasActiveBounds = collected > 0;
            activeMinX = updMinX;
            activeMinY = updMinY;
            activeMinZ = updMinZ;
            activeMaxX = updMaxX;
            activeMaxY = updMaxY;
            activeMaxZ = updMaxZ;
            Set<ItemEntity> prevSet = remainingItems;
            remainingItems = updateRemainingItems;
            updateRemainingItems = prevSet;
            UPDATE_QUEUE.clear();
        }

        REMAINING.clear();
        for (Entity entity : entities) {
            if (!(entity instanceof ItemEntity) || remainingItems.contains(entity)) {
                REMAINING.add(entity);
            }
        }
        return REMAINING;
    }

    private static ItemMeshBatch findOrCreate(ItemStack stack, ItemStackRenderState state) {
        if (stack.isEmpty() || state.isEmpty()) {
            return null;
        }
        List<Object> tokens = ((ItemBatchState.RenderStateTag) state).argon$modelTokens();
        int hash = ItemStack.hashItemAndComponents(stack);
        List<ItemMeshBatch> bucket = BUCKETS.get(hash);
        if (bucket != null) {
            for (int i = 0, n = bucket.size(); i < n; i++) {
                ItemMeshBatch existing = bucket.get(i);
                if (!existing.closed && existing.modelTokens.equals(tokens) && ItemStack.isSameItemSameComponents(existing.stack, stack)) {
                    return existing;
                }
            }
        } else {
            bucket = new ArrayList<>(2);
            BUCKETS.put(hash, bucket);
        }

        List<ItemMeshBatch.Layer> layers = new ArrayList<>();
        ItemStackRenderState.FoilType[] foilHolder = new ItemStackRenderState.FoilType[]{ItemStackRenderState.FoilType.NONE};
        if (!extractStateLayers(state, layers, foilHolder)) {
            return null;
        }
        try {
            AABB bounds = state.getModelBoundingBox();
            ItemMeshBatch batch = new ItemMeshBatch(
                stack,
                tokens,
                bounds,
                layers,
                foilHolder[0],
                true,
                physics
            );
            bucket.add(batch);
            return batch;
        } catch (RuntimeException e) {
            if (REJECTED_ITEMS.add(stack.getItem())) {
                ArgonLog.warn("keeping vanilla renderer for item {} ({})", stack.getItem(), e.toString());
            }
            return null;
        }
    }

    private static boolean extractStateLayers(
        ItemStackRenderState state,
        List<ItemMeshBatch.Layer> outLayers,
        ItemStackRenderState.FoilType[] outFoil
    ) {
        boolean[] rejected = new boolean[1];
        net.minecraft.client.renderer.SubmitNodeCollector[] holder = new net.minecraft.client.renderer.SubmitNodeCollector[1];
        java.lang.reflect.InvocationHandler handler = (proxy, method, args) -> {
            String name = method.getName();
            if ("order".equals(name)) {
                return holder[0];
            }
            if ("submitItem".equals(name) && args != null && args.length == 8) {
                com.mojang.blaze3d.vertex.PoseStack poseStack = (com.mojang.blaze3d.vertex.PoseStack) args[0];
                int outlineColor = (Integer) args[4];
                int[] tints = (int[]) args[5];
                Object rawQuads = args[6];
                ItemStackRenderState.FoilType foil = (ItemStackRenderState.FoilType) args[7];
                if (foil == ItemStackRenderState.FoilType.SPECIAL || outlineColor != 0) {
                    rejected[0] = true;
                    return null;
                }
                if (foil == ItemStackRenderState.FoilType.STANDARD) {
                    outFoil[0] = ItemStackRenderState.FoilType.STANDARD;
                }
                //? if =26.2 {
                /*@SuppressWarnings("unchecked")
                List<BakedQuad> quadList = (List<BakedQuad>) rawQuads;
                *///?} else {
                List<BakedQuad> quadList = ((net.minecraft.client.resources.model.geometry.ItemQuads) rawQuads).all();
                //?}
                if (!quadList.isEmpty()) {
                    outLayers.add(new ItemMeshBatch.Layer(poseStack.last().copy(), quadList, tints));
                }
                return null;
            }
            if (method.getDeclaringClass() == Object.class) {
                return switch (name) {
                    case "toString" -> "ArgonItemQuadCapture";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            rejected[0] = true;
            return null;
        };
        holder[0] = (net.minecraft.client.renderer.SubmitNodeCollector) java.lang.reflect.Proxy.newProxyInstance(
            net.minecraft.client.renderer.SubmitNodeCollector.class.getClassLoader(),
            new Class<?>[]{net.minecraft.client.renderer.SubmitNodeCollector.class},
            handler
        );
        state.submit(new com.mojang.blaze3d.vertex.PoseStack(), holder[0], 0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
        return !rejected[0] && !outLayers.isEmpty();
    }

    public static void prepare(CameraRenderState state) {
        preparedItems = null;
        if (!active) {
            return;
        }
        Vector3f cam = new Vector3f(
            (float) (state.pos.x - originX),
            (float) (state.pos.y - originY),
            (float) (state.pos.z - originZ)
        );
        PREP_BATCHES.clear();
        for (List<ItemMeshBatch> bucket : BUCKETS.values()) {
            for (int i = 0, n = bucket.size(); i < n; i++) {
                ItemMeshBatch batch = bucket.get(i);
                if (batch.count > 0 && !batch.flushed) {
                    PREP_BATCHES.add(batch);
                }
            }
        }
        if (!PREP_BATCHES.isEmpty()) {
            for (int i = 0, n = PREP_BATCHES.size(); i < n; i++) {
                PREP_BATCHES.get(i).upload();
            }
            preparedItems = ItemPipeline.prepare(
                physics ? ItemPipeline.Kind.TUMBLE : ItemPipeline.Kind.DROPPED,
                PREP_BATCHES,
                state.viewRotationMatrix,
                cam,
                clock
            );
        }
        if (shadows != null && shadows.count > 0) {
            shadows.prepare(state.viewRotationMatrix, cam);
        }
    }

    //? if =26.2 {
    /*public static void flushStandalone() {
        if (!active) {
            return;
        }
        if (preparedItems != null) {
            drawCalls += ItemPipeline.drawStandalone(preparedItems);
            List<ItemMeshBatch> batches = preparedItems.batches();
            for (int i = 0, n = batches.size(); i < n; i++) {
                batches.get(i).flushed = true;
            }
            preparedItems = null;
        }
        if (shadows != null && shadows.count > 0) {
            shadows.draw(true);
        }
        active = false;
        evictStale();
    }
    *///?} else {
    public static void flush(RenderPass pass) {
        if (!active || pass == null) {
            return;
        }
        if (preparedItems != null) {
            drawCalls += ItemPipeline.draw(pass, preparedItems);
            List<ItemMeshBatch> batches = preparedItems.batches();
            for (int i = 0, n = batches.size(); i < n; i++) {
                batches.get(i).flushed = true;
            }
            preparedItems = null;
        }
        if (shadows != null && shadows.count > 0) {
            shadows.draw(pass);
        }
        active = false;
        evictStale();
    }
    //?}

    private static void evictStale() {
        Iterator<List<ItemMeshBatch>> it = BUCKETS.values().iterator();
        while (it.hasNext()) {
            List<ItemMeshBatch> bucket = it.next();
            bucket.removeIf(batch -> {
                if (frame - batch.lastFrame > EVICT_AFTER_FRAMES) {
                    batch.close();
                    return true;
                }
                return false;
            });
            if (bucket.isEmpty()) {
                it.remove();
            }
        }
    }

    public static void invalidate() {
        if (RenderSystem.isOnRenderThread()) {
            clear();
        } else {
            Minecraft.getInstance().execute(DroppedItemBatcher::clear);
        }
    }

    private static void clear() {
        active = false;
        generation++;
        for (List<ItemMeshBatch> bucket : BUCKETS.values()) {
            for (int i = 0, n = bucket.size(); i < n; i++) {
                bucket.get(i).close();
            }
        }
        BUCKETS.clear();
        PREP_BATCHES.clear();
        if (shadows != null) {
            shadows.close();
            shadows = null;
        }
        UPDATE_QUEUE.clear();
        REMAINING.clear();
        remainingItems.clear();
        updateRemainingItems.clear();
        LIGHT_CELLS.clear();
        REJECTED_ITEMS.clear();
        DYNAMIC_FOIL_CLASS.clear();
        preparedItems = null;
        updating = false;
        updateIndex = 0;
        sceneInstances = 0;
        sceneCollected = 0;
        sceneCameraEntity = null;
        sceneEntities = null;
        sceneValid = false;
        sceneDirty = true;
        blockCacheDirty = true;
        hasActiveBounds = false;
        failed = false;
    }
}
