package dev.qborder.argon.chunks.engine;

public final class ChunkEngine implements AutoCloseable {
    private static final ChunkEngine INSTANCE = new ChunkEngine();

    private final WorkerPool workerPool = new WorkerPool();
    private final AreaLock areaLock = new AreaLock();
    private final MoveTracker moveTracker = new MoveTracker();
    private final StageTimer stageTimer = new StageTimer();
    private volatile boolean closed;

    private ChunkEngine() {
    }

    public static ChunkEngine get() {
        return INSTANCE;
    }

    public WorkerPool workerPool() {
        return workerPool;
    }

    public AreaLock areaLock() {
        return areaLock;
    }

    public MoveTracker moveTracker() {
        return moveTracker;
    }

    public StageTimer stageTimer() {
        return stageTimer;
    }

    public void resetSession() {
        moveTracker.clear();
        FrameGuard.get().resetSession();
        TaskQueue.resetSession();
        LoadPacer.resetSession();
        TickBudget.resetSession();
        ChunkStats.get().resetSession();
        stageTimer.reset();
    }

    @Override
    public void close() {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            try {
                FrameGuard.get().stop();
            } catch (Throwable ignored) {
            }
            try {
                workerPool.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
