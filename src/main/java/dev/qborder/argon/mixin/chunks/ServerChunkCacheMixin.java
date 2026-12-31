package dev.qborder.argon.mixin.chunks;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.chunks.engine.ChunkEngine;
import dev.qborder.argon.chunks.engine.FrameGuard;
import dev.qborder.argon.chunks.engine.MoveTracker;
import dev.qborder.argon.chunks.engine.TaskQueue;
import dev.qborder.argon.chunks.engine.ThreadHints;
import dev.qborder.argon.chunks.engine.TickBudget;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Unique
    private long argonChunks$tickStartNs;

    @Unique
    private boolean argonChunks$boostedThread;

    @Shadow
    private boolean runDistanceManagerUpdates() {
        throw new AssertionError();
    }

    //? if >=26.3 {
    @ModifyArg(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Ljava/util/concurrent/Executor;Lnet/minecraft/util/thread/BlockableEventLoop;Lnet/minecraft/world/level/chunk/LightChunkGetter;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/entity/ChunkStatusUpdateListener;Lnet/minecraft/world/level/TicketStorage;IZ)V"
        ),
        index = 4,
        require = 0
    )
    //?} else {
    /*@ModifyArg(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Ljava/util/concurrent/Executor;Lnet/minecraft/util/thread/BlockableEventLoop;Lnet/minecraft/world/level/chunk/LightChunkGetter;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/entity/ChunkStatusUpdateListener;Ljava/util/function/Supplier;Lnet/minecraft/world/level/TicketStorage;IZ)V"
        ),
        index = 4,
        require = 0
    )
    *///?}
    private Executor argonChunks$workerExecutor(Executor original) {
        return ChunkLoadConfig.engineActive() ? ChunkEngine.get().workerPool().executor() : original;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void argonChunks$trackPlayers(BooleanSupplier hasTimeLeft, boolean tickChunks, CallbackInfo ci) {
        if (!ChunkLoadConfig.engineActive()) {
            return;
        }
        this.argonChunks$tickStartNs = System.nanoTime();
        MinecraftServer server = this.level.getServer();
        if (server != null) {
            TickBudget.recordOnlinePlayers(server.getPlayerList().getPlayerCount());
        }
        if (!this.argonChunks$boostedThread) {
            this.argonChunks$boostedThread = true;
            try {
                ThreadHints.preferPCoreCurrentThread();
            } catch (Throwable ignored) {
            }
        }
        MoveTracker tracker = ChunkEngine.get().moveTracker();
        List<ServerPlayer> players = this.level.players();
        String dimKey = this.level.dimension().identifier().toString();
        if (players.isEmpty()) {
            if (tracker.getAnyActiveMotions().length != 0) {
                tracker.updateDimension(dimKey, MoveTracker.EMPTY_MOTIONS);
            }
            return;
        }
        MoveTracker.PlayerMotion[] motions = new MoveTracker.PlayerMotion[players.size()];
        long gameTime = this.level.getGameTime();
        int dimHash = System.identityHashCode(this.level);
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            Vec3 pos = p.position();
            Vec3 vel = p.getDeltaMovement();
            Vec3 look = p.getLookAngle();
            motions[i] = tracker.recordTick(p.getId(), dimHash, pos.x, pos.y, pos.z, vel.x, vel.z, look.x, look.z, gameTime);
        }
        tracker.updateDimension(dimKey, motions);
        if (ChunkLoadConfig.velocityConeScheduler) {
            TaskQueue.onMotionsUpdated(motions);
        }
    }

    @Inject(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;runDistanceManagerUpdates()Z", shift = Shift.AFTER)
    )
    private void argonChunks$extraDistancePasses(BooleanSupplier hasTimeLeft, boolean tickChunks, CallbackInfo ci) {
        int passes = ChunkLoadConfig.distancePasses();
        for (int pass = 1; pass < passes; pass++) {
            this.runDistanceManagerUpdates();
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void argonChunks$recordTickTime(BooleanSupplier hasTimeLeft, boolean tickChunks, CallbackInfo ci) {
        if (!ChunkLoadConfig.engineActive() || this.argonChunks$tickStartNs == 0L) {
            return;
        }
        double tickMs = (System.nanoTime() - this.argonChunks$tickStartNs) / 1_000_000.0D;
        MinecraftServer server = this.level.getServer();
        if (server != null) {
            int tickCount = server.getTickCount();
            TickBudget.recordDimTickMs(tickCount, tickMs);
            if (tickMs > 25.0D && ChunkLoadConfig.adaptiveGovernor) {
                FrameGuard.get().onServerTick(tickCount, tickMs);
            }
        }
    }
}
