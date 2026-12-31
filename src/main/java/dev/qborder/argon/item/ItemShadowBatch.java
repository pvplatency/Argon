package dev.qborder.argon.item;

//? if =26.2 {
/*import com.mojang.blaze3d.buffers.GpuBuffer;
*///?} else {
import com.mojang.renderpearl.api.buffers.GpuBuffer;
//?}
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

public final class ItemShadowBatch implements AutoCloseable {
    private static final int INSTANCE_BYTES = 48;
    private static final Identifier SHADOW_TEX = Identifier.withDefaultNamespace("textures/misc/shadow.png");
    private static final Receiver EMPTY = new Receiver(null, 0.0F);

    public final Long2ObjectOpenHashMap<Receiver> receivers = new Long2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private GpuBuffer instances;
    private ByteBuffer data;
    private ByteBuffer previous;
    private ByteBuffer updateData;
    private int capacity;
    private int updateCapacity;
    private int gpuCapacity;
    private int uploadedCount;
    private boolean dirty;
    private ItemPipeline.PreparedShadows prepared;

    public int count;
    public int updateCount;
    public int retainedCount;
    public boolean flushed;

    public void add(ItemEntity entity, float partialTick, double originX, double originY, double originZ) {
        if (entity.isInvisible()) {
            return;
        }
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX());
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY());
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ());
        int minX = Mth.floor(x - 0.15F);
        int maxX = Mth.floor(x + 0.15F);
        int minY = Mth.floor(y - 0.15F);
        int maxY = Mth.floor(y);
        int minZ = Mth.floor(z - 0.15F);
        int maxZ = Mth.floor(z + 0.15F);
        Level level = entity.level();

        for (int bx = minX; bx <= maxX; bx++) {
            for (int bz = minZ; bz <= maxZ; bz++) {
                for (int by = minY; by <= maxY; by++) {
                    long key = BlockPos.asLong(bx, by, bz);
                    Receiver rec = this.receivers.get(key);
                    if (rec == null) {
                        rec = computeReceiver(level, bx, by, bz);
                        this.receivers.put(key, rec);
                    }
                    if (rec.bounds == null) {
                        continue;
                    }
                    this.dirty = true;
                    if (this.count == this.capacity) {
                        int next = Math.max(64, this.capacity * 2);
                        int bytes = next * INSTANCE_BYTES;
                        this.capacity = next;
                        this.data = this.data == null ? MemoryUtil.memAlloc(bytes) : MemoryUtil.memRealloc(this.data, bytes);
                        if (this.previous == null || this.previous.capacity() < bytes) {
                            this.previous = this.previous == null ? MemoryUtil.memAlloc(bytes) : MemoryUtil.memRealloc(this.previous, bytes);
                        }
                    }
                    AABB b = rec.bounds;
                    long addr = MemoryUtil.memAddress(this.data) + (long) this.count++ * INSTANCE_BYTES;
                    MemoryUtil.memPutFloat(addr, (float) (b.minX - originX));
                    MemoryUtil.memPutFloat(addr + 4L, (float) (b.minY - originY));
                    MemoryUtil.memPutFloat(addr + 8L, (float) (b.minZ - originZ));
                    MemoryUtil.memPutFloat(addr + 12L, (float) (b.maxX - originX));
                    MemoryUtil.memPutFloat(addr + 16L, (float) (b.maxZ - originZ));
                    MemoryUtil.memPutFloat(addr + 20L, (float) (x - originX));
                    MemoryUtil.memPutFloat(addr + 24L, (float) (z - originZ));
                    MemoryUtil.memPutFloat(addr + 28L, rec.brightness);
                    MemoryUtil.memPutFloat(addr + 32L, 0.15F);
                    MemoryUtil.memPutFloat(addr + 36L, (float) (y - by));
                    MemoryUtil.memPutFloat(addr + 40L, (float) (y - originY));
                    MemoryUtil.memPutInt(addr + 44L, 0);
                }
            }
        }
    }

    private Receiver computeReceiver(Level level, int bx, int by, int bz) {
        this.cursor.set(bx, by - 1, bz);
        BlockState state = level.getBlockState(this.cursor);
        if (state.getRenderShape() == RenderShape.INVISIBLE || !state.isCollisionShapeFullBlock(level, this.cursor)) {
            return EMPTY;
        }
        VoxelShape shape = state.getShape(level, this.cursor);
        if (shape.isEmpty()) {
            return EMPTY;
        }
        AABB bounds = shape.bounds().move(bx, by, bz);
        this.cursor.setY(by);
        int light = level.getMaxLocalRawBrightness(this.cursor);
        if (light <= 3) {
            return EMPTY;
        }
        return new Receiver(bounds, Lightmap.getBrightness(level.dimensionType(), light));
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
        this.dirty = true;
    }

    public long prepare(Matrix4fc view, Vector3fc camera) {
        this.prepared = null;
        if (this.count <= 0 || this.flushed) {
            return 0L;
        }
        long uploaded = 0L;
        int bytes = this.count * INSTANCE_BYTES;
        boolean changed = this.gpuCapacity < this.capacity
            || this.uploadedCount != this.count
            || (this.dirty && this.data.slice(0, bytes).mismatch(this.previous.slice(0, bytes)) >= 0);
        if (this.gpuCapacity < this.capacity) {
            if (this.instances != null) {
                this.instances.close();
                this.instances = null;
            }
            this.gpuCapacity = this.capacity;
        }
        if (changed || this.instances == null) {
            this.instances = ItemPipeline.uploadSlice(
                this.instances,
                "Argon item shadow instances",
                this.data,
                (long) this.capacity * INSTANCE_BYTES,
                0,
                bytes
            );
            MemoryUtil.memCopy(MemoryUtil.memAddress(this.data), MemoryUtil.memAddress(this.previous), bytes);
            uploaded = bytes;
        }
        this.uploadedCount = this.count;
        this.dirty = false;
        this.prepared = ItemPipeline.prepareShadows(this.instances, this.count, view, camera, SHADOW_TEX);
        return uploaded;
    }

    public boolean draw(
        //? if =26.2 {
        /*boolean standalone
        *///?} else {
        com.mojang.renderpearl.api.commands.RenderPass pass
        //?}
    ) {
        if (this.prepared == null || this.flushed) {
            return false;
        }
        //? if =26.2 {
        /*ItemPipeline.drawShadowsStandalone(this.prepared);
        *///?} else {
        ItemPipeline.drawShadows(pass, this.prepared);
        //?}
        this.prepared = null;
        this.flushed = true;
        return true;
    }

    @Override
    public void close() {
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
        this.receivers.clear();
        this.prepared = null;
    }

    private record Receiver(AABB bounds, float brightness) {
    }
}
