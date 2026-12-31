package dev.qborder.argon.mixin.item;

import dev.qborder.argon.item.DroppedItemBatcher;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelItemDirtyMixin {
    @Inject(method = "addEntity", at = @At("HEAD"))
    private void argon$onAddEntity(Entity entity, CallbackInfo ci) {
        if (entity instanceof ItemEntity) {
            DroppedItemBatcher.markSceneDirty();
        }
    }

    @Inject(method = "removeEntity", at = @At("HEAD"))
    private void argon$onRemoveEntity(int id, Entity.RemovalReason reason, CallbackInfo ci) {
        Entity entity = ((ClientLevel) (Object) this).getEntity(id);
        if (entity instanceof ItemEntity) {
            DroppedItemBatcher.markSceneDirty();
        }
    }

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void argon$onBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        DroppedItemBatcher.markBlockDirty(pos.getX(), pos.getY(), pos.getZ());
    }

    @Inject(method = "onChunkLoaded", at = @At("HEAD"))
    private void argon$onChunkLoaded(net.minecraft.world.level.ChunkPos pos, CallbackInfo ci) {
        DroppedItemBatcher.markChunkDirty(pos.x(), pos.z());
    }

    @Inject(method = "unload", at = @At("HEAD"))
    private void argon$onChunkUnloaded(LevelChunk chunk, CallbackInfo ci) {
        DroppedItemBatcher.markChunkDirty(chunk.getPos().x(), chunk.getPos().z());
    }
}
