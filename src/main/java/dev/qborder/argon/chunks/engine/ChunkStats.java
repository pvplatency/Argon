package dev.qborder.argon.chunks.engine;

import java.util.concurrent.atomic.LongAdder;

public final class ChunkStats {
    private static final ChunkStats INSTANCE = new ChunkStats();

    private final LongAdder clientLoads = new LongAdder();
    private final LongAdder serverSends = new LongAdder();
    private final LongAdder featuresDone = new LongAdder();
    private final LongAdder noiseDone = new LongAdder();
    private final LongAdder surfaceDone = new LongAdder();
    private final LongAdder biomesDone = new LongAdder();
    private final LongAdder structuresDone = new LongAdder();

    private ChunkStats() {
    }

    public static ChunkStats get() {
        return INSTANCE;
    }

    public void recordClientLoad() {
        clientLoads.increment();
    }

    public void recordServerSends(int count) {
        if (count > 0) {
            serverSends.add(count);
        }
    }

    public void recordStage(StageTimer.Stage stage) {
        switch (stage) {
            case FEATURES -> featuresDone.increment();
            case NOISE -> noiseDone.increment();
            case SURFACE -> surfaceDone.increment();
            case BIOMES -> biomesDone.increment();
            case STRUCTURE_STARTS -> structuresDone.increment();
            default -> {
            }
        }
    }

    public long clientLoads() {
        return clientLoads.sum();
    }

    public long serverSends() {
        return serverSends.sum();
    }

    public long featuresDone() {
        return featuresDone.sum();
    }

    public long noiseDone() {
        return noiseDone.sum();
    }

    public long surfaceDone() {
        return surfaceDone.sum();
    }

    public long biomesDone() {
        return biomesDone.sum();
    }

    public long structuresDone() {
        return structuresDone.sum();
    }

    public void resetSession() {
        clientLoads.reset();
        serverSends.reset();
        featuresDone.reset();
        noiseDone.reset();
        surfaceDone.reset();
        biomesDone.reset();
        structuresDone.reset();
    }
}
