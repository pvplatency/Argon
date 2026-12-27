package dev.qborder.argon.chunks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

public final class ChunkSendOrder {
    private ChunkSendOrder() {
    }

    public static List<LevelChunk> sort(List<LevelChunk> chunks, ServerPlayer player) {
        if (!ChunkLoadConfig.enabled || !ChunkLoadConfig.chunkPriority || chunks.size() <= 1) {
            return chunks;
        }
        Vec3 look = player.getViewVector(1.0F);
        Vec3 motion = player.getDeltaMovement();
        ChunkPos center = player.chunkPosition();
        int aheadX = center.x() + directionSign(look.x + motion.x * 6.0);
        int aheadZ = center.z() + directionSign(look.z + motion.z * 6.0);
        int centerMidX = center.getMiddleBlockX();
        int centerMidZ = center.getMiddleBlockZ();
        double lookX = look.x;
        double lookZ = look.z;

        int size = chunks.size();
        int[] scores = new int[size];
        Integer[] order = new Integer[size];
        for (int i = 0; i < size; i++) {
            ChunkPos pos = chunks.get(i).getPos();
            scores[i] = score(pos, center.x(), center.z(), aheadX, aheadZ, centerMidX, centerMidZ, lookX, lookZ);
            order[i] = i;
        }

        Arrays.sort(order, Comparator.comparingInt(i -> scores[i]));
        List<LevelChunk> sorted = new ArrayList<>(size);
        for (int idx : order) {
            sorted.add(chunks.get(idx));
        }
        return sorted;
    }

    private static int score(
        ChunkPos pos,
        int centerX,
        int centerZ,
        int aheadX,
        int aheadZ,
        int centerMidX,
        int centerMidZ,
        double lookX,
        double lookZ
    ) {
        int distCenter = Math.max(Math.abs(pos.x() - centerX), Math.abs(pos.z() - centerZ));
        int distAhead = Math.max(Math.abs(pos.x() - aheadX), Math.abs(pos.z() - aheadZ));
        double dx = pos.getMiddleBlockX() - centerMidX;
        double dz = pos.getMiddleBlockZ() - centerMidZ;
        double lenSq = dx * dx + dz * dz;
        double dot = lenSq > 0.0 ? (dx * lookX + dz * lookZ) / Math.sqrt(lenSq) : 0.0;
        return distCenter * 10 + distAhead * 6 - (int) (dot * 24.0);
    }

    private static int directionSign(double value) {
        if (value > 0.2) {
            return 1;
        }
        if (value < -0.2) {
            return -1;
        }
        return 0;
    }
}
