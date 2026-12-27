package dev.qborder.argon.chunks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;

public final class ChunkRateController {
    private ChunkRateController() {
    }

    public static float serverMultiplier(int pingMs, int unacknowledged, int maxUnacknowledged, boolean memoryConnection, MinecraftServer server) {
        if (!ChunkLoadConfig.enabled) {
            return 1.0F;
        }
        float netFactor = networkFactor(pingMs, unacknowledged, maxUnacknowledged, memoryConnection);
        float shareFactor = fairShareFactor(server);
        return netFactor * shareFactor;
    }

    public static float boostClientRate(float vanillaRate) {
        if (!ChunkLoadConfig.enabled) {
            return vanillaRate;
        }
        float boosted = vanillaRate * ChunkLoadConfig.clientMultiplier() * clientPingFactor();
        return Math.max(boosted, ChunkLoadConfig.minBoosted());
    }

    private static float networkFactor(int pingMs, int unacknowledged, int maxUnacknowledged, boolean memoryConnection) {
        if (!ChunkLoadConfig.networkAdaptation) {
            return 1.0F;
        }
        float ping = pingFactor(pingMs, memoryConnection);
        float loss = backpressureFactor(unacknowledged, maxUnacknowledged);
        float combined = ping * loss;
        if (ChunkLoadConfig.compatibilityMode) {
            combined = Math.clamp(combined, 0.75F, 1.15F);
        }
        return combined;
    }

    private static float pingFactor(int pingMs, boolean memoryConnection) {
        int lan = ChunkLoadConfig.lanPingThresholdMs;
        int high = ChunkLoadConfig.highPingThresholdMs;
        if (memoryConnection || pingMs <= lan) {
            return 1.4F;
        }
        if (pingMs >= high) {
            return Math.clamp(1.0F - (pingMs - high) / 400.0F, 0.35F, 1.0F);
        }
        float t = (float) (pingMs - lan) / Math.max(1, high - lan);
        return Mth.lerp(t, 1.4F, 1.0F);
    }

    private static float backpressureFactor(int unacknowledged, int maxUnacknowledged) {
        if (maxUnacknowledged <= 0) {
            return 1.0F;
        }
        float fill = (float) unacknowledged / maxUnacknowledged;
        if (fill >= 0.9F) {
            return 0.5F;
        }
        if (fill >= 0.7F) {
            return 0.7F;
        }
        if (fill >= 0.5F) {
            return 0.85F;
        }
        return 1.0F;
    }

    private static float fairShareFactor(MinecraftServer server) {
        if (!ChunkLoadConfig.fairShare || server == null) {
            return 1.0F;
        }
        int players = server.getPlayerCount();
        if (players <= 0) {
            return 1.0F;
        }
        double tickMs = server.getAverageTickTimeNanos() / 1_000_000.0;
        double tps = tickMs > 0.0 ? Math.min(20.0, 1000.0 / tickMs) : 20.0;
        if (players == 1 && tps >= 19.0) {
            return 1.0F;
        }
        float tpsFactor = Math.clamp((float) (tps / 20.0), 0.35F, 1.0F);
        float share = 1.0F / players;
        float blended = share + (1.0F - share) * tpsFactor;
        if (ChunkLoadConfig.compatibilityMode) {
            blended = Math.max(blended, 0.85F);
        }
        return Math.clamp(blended, 0.25F, 1.0F);
    }

    private static float clientPingFactor() {
        if (!ChunkLoadConfig.networkAdaptation) {
            return 1.0F;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) {
            return 1.0F;
        }
        PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
        if (info == null) {
            return 1.0F;
        }
        int ping = info.getLatency();
        int lan = ChunkLoadConfig.lanPingThresholdMs;
        int high = ChunkLoadConfig.highPingThresholdMs;
        float lanBoost = ChunkLoadConfig.compatibilityMode ? 1.1F : 1.25F;
        if (ping <= lan) {
            return lanBoost;
        }
        if (ping >= high) {
            float floor = ChunkLoadConfig.compatibilityMode ? 0.8F : 0.5F;
            return Math.max(floor, 1.0F - (ping - high) / 500.0F);
        }
        float t = (float) (ping - lan) / Math.max(1, high - lan);
        return lanBoost + (1.0F - lanBoost) * t;
    }
}
