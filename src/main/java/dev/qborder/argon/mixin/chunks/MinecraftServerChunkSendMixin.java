package dev.qborder.argon.mixin.chunks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerChunkSendMixin {
    @WrapOperation(
        method = "tickChildren",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/PlayerChunkSender;sendNextChunks(Lnet/minecraft/server/level/ServerPlayer;)V")
    )
    private void argonChunks$sendMultiplePasses(PlayerChunkSender sender, ServerPlayer player, Operation<Void> original) {
        int passes = ChunkLoadConfig.sendPasses();
        for (int pass = 0; pass < passes; pass++) {
            original.call(sender, player);
        }
    }
}
