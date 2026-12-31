package dev.qborder.argon.mixin.chunks;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.qborder.argon.chunks.ChunkSaveCompressor;
import java.io.IOException;
import java.nio.ByteBuffer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(RegionFileStorage.class)
public abstract class RegionFileStorageMixin {
    //? if >=26.4 {
    @Shadow
    protected abstract RegionFile getOrCreateRegionFile(ChunkPos pos) throws IOException;
    //?} else {
    /*@Shadow
    protected abstract RegionFile getRegionFile(ChunkPos pos) throws IOException;
    *///?}

    @WrapMethod(method = "write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)V")
    private void argon$writePrecompressed(ChunkPos pos, @Nullable CompoundTag tag, Operation<Void> original) throws IOException {
        if (tag == null) {
            original.call(pos, null);
            return;
        }
        //? if >=26.4 {
        RegionFile file = this.getOrCreateRegionFile(pos);
        //?} else {
        /*RegionFile file = this.getRegionFile(pos);
        *///?}
        RegionFileAccessor acc = (RegionFileAccessor) file;
        ByteBuffer pre = ChunkSaveCompressor.take(tag, acc.argon$getVersion());
        if (pre == null) {
            original.call(pos, tag);
        } else {
            acc.argon$writeChunk(pos, pre);
        }
    }
}
