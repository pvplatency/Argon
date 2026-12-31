package dev.qborder.argon.chunks.engine;

import dev.qborder.argon.chunks.ChunkLoadConfig;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;
import net.minecraft.world.level.ChunkPos;

public final class AreaLock {
    private static final int R1_COLORS = 9;
    private static final int R1_MASK = (1 << R1_COLORS) - 1;
    private static final int MAX_RADIUS = 16;
    private static final int MAX_ATTEMPTS = 8;

    private static final int STRIPE_SHIFT = computeStripeShift();
    private static final int STRIPE_COUNT = 1 << STRIPE_SHIFT;
    private static final int STRIPE_RIGHT_SHIFT = 64 - STRIPE_SHIFT;

    private static final int ACQUIRE_OK = 0;
    private static final int ACQUIRE_PARKED = 1;
    private static final int ACQUIRE_REENQUEUED = 2;

    private static final CompletableFuture<Void> COMPLETED = CompletableFuture.completedFuture(null);
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);
    private static final ThreadLocal<double[]> HEADING = ThreadLocal.withInitial(() -> new double[3]);

    private static int computeStripeShift() {
        int cpus = Runtime.getRuntime().availableProcessors();
        if (cpus > 32) {
            return 10;
        }
        if (cpus > 16) {
            return 9;
        }
        return 8;
    }

    private static final class Scratch {
        long[] keys = new long[16];
        int[] stripes = new int[16];

        void ensure(int needed) {
            if (keys.length < needed) {
                int next = Math.max(needed, keys.length << 1);
                keys = new long[next];
                stripes = new int[next];
            }
        }
    }

    private static final class CellStripe {
        private static final int INIT_CAP = 16;

        private long[] keys = new long[INIT_CAP];
        private Request<?>[] owners = new Request<?>[INIT_CAP];
        @SuppressWarnings("unchecked")
        private ArrayDeque<Request<?>>[] waiters = new ArrayDeque[INIT_CAP];
        @SuppressWarnings("unchecked")
        private ArrayDeque<CompletableFuture<Void>>[] fences = new ArrayDeque[INIT_CAP];
        private int mask = INIT_CAP - 1;
        private int resizeThreshold = (INIT_CAP * 2) / 3;
        private volatile int size;

        private static int slotIdx(long key, int mask) {
            long h = key ^ (key >>> 30);
            h *= 0xbf58476d1ce4e5b9L;
            return ((int) (h ^ (h >>> 27))) & mask;
        }

        int findSlot(long key) {
            long[] ks = this.keys;
            Request<?>[] os = this.owners;
            int m = this.mask;
            int idx = slotIdx(key, m);
            while (true) {
                if (os[idx] == null) {
                    return -1;
                }
                if (ks[idx] == key) {
                    return idx;
                }
                idx = (idx + 1) & m;
            }
        }

        void addWaiter(int slot, Request<?> req) {
            ArrayDeque<Request<?>> q = waiters[slot];
            if (q == null) {
                q = new ArrayDeque<>(4);
                waiters[slot] = q;
            }
            q.addLast(req);
        }

        void addFence(int slot, CompletableFuture<Void> fence) {
            ArrayDeque<CompletableFuture<Void>> q = fences[slot];
            if (q == null) {
                q = new ArrayDeque<>(2);
                fences[slot] = q;
            }
            q.addLast(fence);
        }

        boolean isOwner(int slot, Request<?> req) {
            return owners[slot] == req;
        }

        ArrayDeque<Request<?>> takeWaiters(int slot) {
            return waiters[slot];
        }

        ArrayDeque<CompletableFuture<Void>> takeFences(int slot) {
            return fences[slot];
        }

        void insert(long key, Request<?> req) {
            if (size >= resizeThreshold) {
                rehash(keys.length << 1);
            }
            long[] ks = this.keys;
            Request<?>[] os = this.owners;
            int m = this.mask;
            int idx = slotIdx(key, m);
            while (os[idx] != null) {
                idx = (idx + 1) & m;
            }
            ks[idx] = key;
            os[idx] = req;
            size++;
        }

        void removeAt(int idx) {
            long[] ks = this.keys;
            Request<?>[] os = this.owners;
            ArrayDeque<Request<?>>[] ws = this.waiters;
            ArrayDeque<CompletableFuture<Void>>[] fs = this.fences;
            int m = this.mask;

            int empty = idx;
            int scan = (idx + 1) & m;
            while (true) {
                Request<?> owner = os[scan];
                if (owner == null) {
                    break;
                }
                int ideal = slotIdx(ks[scan], m);
                boolean move = empty < scan ? (ideal <= empty || ideal > scan) : (ideal <= empty && ideal > scan);
                if (move) {
                    ks[empty] = ks[scan];
                    os[empty] = owner;
                    ws[empty] = ws[scan];
                    fs[empty] = fs[scan];
                    empty = scan;
                }
                scan = (scan + 1) & m;
            }
            ks[empty] = 0L;
            os[empty] = null;
            ws[empty] = null;
            fs[empty] = null;
            size--;
        }

        @SuppressWarnings("unchecked")
        private void rehash(int newCap) {
            long[] oldKs = this.keys;
            Request<?>[] oldOs = this.owners;
            ArrayDeque<Request<?>>[] oldWs = this.waiters;
            ArrayDeque<CompletableFuture<Void>>[] oldFs = this.fences;

            long[] newKs = new long[newCap];
            Request<?>[] newOs = new Request<?>[newCap];
            ArrayDeque<Request<?>>[] newWs = new ArrayDeque[newCap];
            ArrayDeque<CompletableFuture<Void>>[] newFs = new ArrayDeque[newCap];
            int newMask = newCap - 1;

            for (int i = 0; i < oldOs.length; i++) {
                Request<?> owner = oldOs[i];
                if (owner == null) {
                    continue;
                }
                long key = oldKs[i];
                int idx = slotIdx(key, newMask);
                while (newOs[idx] != null) {
                    idx = (idx + 1) & newMask;
                }
                newKs[idx] = key;
                newOs[idx] = owner;
                newWs[idx] = oldWs[i];
                newFs[idx] = oldFs[i];
            }
            this.keys = newKs;
            this.owners = newOs;
            this.waiters = newWs;
            this.fences = newFs;
            this.mask = newMask;
            this.resizeThreshold = (newCap * 2) / 3;
        }

        int ownedCount() {
            return size;
        }
    }

    private static final class RadiusBand {
        final int radius;
        final int colorCount;
        final ConcurrentLinkedQueue<Request<?>>[] queues;
        volatile int activeColor;
        final AtomicInteger queued = new AtomicInteger();

        @SuppressWarnings("unchecked")
        RadiusBand(int radius) {
            this.radius = radius;
            int period = (radius << 1) + 1;
            int count = period * period;
            this.colorCount = count;
            ConcurrentLinkedQueue<Request<?>>[] q = new ConcurrentLinkedQueue[count];
            for (int i = 0; i < count; i++) {
                q[i] = new ConcurrentLinkedQueue<>();
            }
            this.queues = q;
        }
    }

    private static final class Request<T> implements Runnable {
        final AreaLock owner;
        final int cx;
        final int cz;
        final int radius;
        final int color;
        final RadiusBand band;
        final Supplier<T> work;
        final Supplier<CompletableFuture<T>> asyncWork;
        final Executor exec;
        final CompletableFuture<T> future;
        final AtomicBoolean wasPending = new AtomicBoolean();

        Request(
            AreaLock owner, int cx, int cz, int radius, int color, RadiusBand band,
            Supplier<T> work, Supplier<CompletableFuture<T>> asyncWork,
            Executor exec, CompletableFuture<T> future
        ) {
            this.owner = owner;
            this.cx = cx;
            this.cz = cz;
            this.radius = radius;
            this.color = color;
            this.band = band;
            this.work = work;
            this.asyncWork = asyncWork;
            this.exec = exec;
            this.future = future;
        }

        @Override
        public void run() {
            AreaLock lock = this.owner;
            if (this.asyncWork != null) {
                CompletableFuture<T> inner;
                try {
                    inner = this.asyncWork.get();
                } catch (Throwable t) {
                    lock.completed.increment();
                    lock.releaseAndPump(this);
                    future.completeExceptionally(t);
                    return;
                } finally {
                    if (FrameGuard.get().hasActiveClientFrames()) {
                        WorkerPool.recordCurrentAlloc();
                    }
                }
                if (inner == null) {
                    lock.completed.increment();
                    lock.releaseAndPump(this);
                    future.complete(null);
                    return;
                }
                if (inner.isDone()) {
                    T res = null;
                    Throwable err = null;
                    try {
                        res = inner.join();
                    } catch (java.util.concurrent.CompletionException ce) {
                        err = ce.getCause() != null ? ce.getCause() : ce;
                    } catch (Throwable t) {
                        err = t;
                    }
                    lock.completed.increment();
                    lock.releaseAndPump(this);
                    if (err != null) {
                        future.completeExceptionally(err);
                    } else {
                        future.complete(res);
                    }
                    return;
                }
                inner.whenComplete((res, err) -> {
                    lock.completed.increment();
                    lock.releaseAndPump(this);
                    if (err != null) {
                        future.completeExceptionally(err);
                    } else {
                        future.complete(res);
                    }
                });
                return;
            }
            try {
                T res = this.work.get();
                if (FrameGuard.get().hasActiveClientFrames()) {
                    WorkerPool.recordCurrentAlloc();
                }
                lock.completed.increment();
                lock.releaseAndPump(this);
                future.complete(res);
            } catch (Throwable t) {
                if (FrameGuard.get().hasActiveClientFrames()) {
                    WorkerPool.recordCurrentAlloc();
                }
                lock.completed.increment();
                lock.releaseAndPump(this);
                future.completeExceptionally(t);
            }
        }
    }

    private final CellStripe[] stripes;
    private final ConcurrentLinkedQueue<Request<?>>[] r1Queues;
    private final ConcurrentLinkedQueue<Request<?>> urgentQueue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger r1Mask = new AtomicInteger();
    private volatile int activeR1Color;
    private volatile RadiusBand[] extraBands;
    private volatile int activeBandIdx;
    private final Object bandLock = new Object();

    private final AtomicInteger activeDispatched = new AtomicInteger();
    private final AtomicInteger pendingTasks = new AtomicInteger();
    private final AtomicInteger pumpWip = new AtomicInteger();
    private final LongAdder completed = new LongAdder();

    @SuppressWarnings("unchecked")
    public AreaLock() {
        CellStripe[] table = new CellStripe[STRIPE_COUNT];
        for (int i = 0; i < STRIPE_COUNT; i++) {
            table[i] = new CellStripe();
        }
        this.stripes = table;
        ConcurrentLinkedQueue<Request<?>>[] q = new ConcurrentLinkedQueue[R1_COLORS];
        for (int i = 0; i < R1_COLORS; i++) {
            q[i] = new ConcurrentLinkedQueue<>();
        }
        this.r1Queues = q;
    }

    private static int stripeIdx(long key) {
        long z = key + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= (z >>> 31);
        return (int) (z >>> STRIPE_RIGHT_SHIFT);
    }

    public static int color(int cx, int cz, int radius) {
        int r = Math.clamp(radius, 1, MAX_RADIUS);
        if (r == 1) {
            return Math.floorMod(cx, 3) + 3 * Math.floorMod(cz, 3);
        }
        int period = (r << 1) + 1;
        return Math.floorMod(cx, period) + period * Math.floorMod(cz, period);
    }

    public int activeCount() {
        return activeDispatched.get();
    }

    public int pendingCount() {
        return Math.max(0, pendingTasks.get());
    }

    public long completedCount() {
        return completed.sum();
    }

    private RadiusBand bandFor(int radius) {
        int r = Math.min(radius, MAX_RADIUS);
        RadiusBand[] bands = this.extraBands;
        if (bands != null) {
            for (RadiusBand b : bands) {
                if (b.radius == r) {
                    return b;
                }
            }
        }
        synchronized (bandLock) {
            bands = this.extraBands;
            if (bands != null) {
                for (RadiusBand b : bands) {
                    if (b.radius == r) {
                        return b;
                    }
                }
                RadiusBand created = new RadiusBand(r);
                RadiusBand[] next = Arrays.copyOf(bands, bands.length + 1);
                next[bands.length] = created;
                this.extraBands = next;
                return created;
            }
            RadiusBand created = new RadiusBand(r);
            this.extraBands = new RadiusBand[]{created};
            return created;
        }
    }

    private static int maxConcurrent() {
        int workers = Math.max(1, ChunkLoadConfig.activeWorkers);
        if (TaskQueue.hasUrgent() || TaskQueue.isServerBlocked()) {
            return workers;
        }
        int limit = workers;
        if (TaskQueue.hasQueued()) {
            int reserved = TaskQueue.reservedUpstreamWorkers(workers);
            int soft = workers >= 6
                ? Math.min(reserved, Math.max(1, TaskQueue.inFlightCount() >= reserved ? reserved - 1 : reserved / 2))
                : reserved;
            limit = Math.max(1, workers - soft);
        }
        FrameGuard gov = FrameGuard.get();
        if (gov.isRunning() && gov.hasActiveClientFrames()) {
            limit = Math.min(limit, Math.max(1, gov.inFlightCap(workers)));
        }
        return limit;
    }

    private void setBit(int color) {
        int bit = 1 << color;
        while (true) {
            int cur = r1Mask.get();
            if ((cur & bit) != 0 || r1Mask.compareAndSet(cur, cur | bit)) {
                return;
            }
        }
    }

    private void clearBitIfEmpty(int color, ConcurrentLinkedQueue<Request<?>> q) {
        int bit = 1 << color;
        while (true) {
            int cur = r1Mask.get();
            int next = cur & ~bit;
            if (cur == next || r1Mask.compareAndSet(cur, next)) {
                break;
            }
        }
        if (!q.isEmpty()) {
            setBit(color);
        }
    }

    private void enqueueReady(Request<?> req) {
        RadiusBand band = req.band;
        if (band == null) {
            long up = TaskQueue.urgentPacked();
            if (up != TaskQueue.NO_URGENT) {
                int ux = ChunkPos.getX(up);
                int uz = ChunkPos.getZ(up);
                if (Math.max(Math.abs((long) req.cx - ux), Math.abs((long) req.cz - uz)) <= 1L) {
                    urgentQueue.offer(req);
                    return;
                }
            }
            r1Queues[req.color].offer(req);
            setBit(req.color);
            return;
        }
        band.queues[req.color].offer(req);
        band.queued.incrementAndGet();
    }

    private boolean hasAnyReady() {
        if (!urgentQueue.isEmpty() || r1Mask.get() != 0) {
            return true;
        }
        RadiusBand[] extras = this.extraBands;
        if (extras != null) {
            for (RadiusBand b : extras) {
                if (b.queued.get() > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private Request<?> pollR1() {
        Request<?> urgent = urgentQueue.poll();
        if (urgent != null) {
            return urgent;
        }
        int mask = r1Mask.get() & R1_MASK;
        if (mask == 0) {
            return null;
        }
        MoveTracker.PlayerMotion[] motions = ChunkEngine.get().moveTracker().getAnyActiveMotions();
        if (motions.length > 0 && motions[0] != null) {
            MoveTracker.PlayerMotion primary = motions[0];
            int pcx = ((int) Math.floor(primary.x)) >> 4;
            int pcz = ((int) Math.floor(primary.z)) >> 4;
            double[] params = HEADING.get();
            LookAhead.computeHeading(primary.vx, primary.vz, primary.lookX, primary.lookZ, params);
            int bestFree = -1;
            double bestFreeScore = Double.POSITIVE_INFINITY;
            int bestFallback = -1;
            double bestFallbackScore = Double.POSITIVE_INFINITY;
            int scan = mask;
            while (scan != 0) {
                int c = Integer.numberOfTrailingZeros(scan);
                scan &= scan - 1;
                ConcurrentLinkedQueue<Request<?>> q = r1Queues[c];
                Request<?> head = q.peek();
                if (head == null) {
                    clearBitIfEmpty(c, q);
                    continue;
                }
                double eff = LookAhead.effectiveDistanceWithHeading(pcx, pcz, params[0], params[1], params[2], head.cx, head.cz);
                long key = (((long) head.cx) << 32) | (head.cz & 0xFFFFFFFFL);
                if (stripes[stripeIdx(key)].ownedCount() == 0) {
                    if (eff < bestFreeScore) {
                        bestFreeScore = eff;
                        bestFree = c;
                    }
                } else if (eff < bestFallbackScore) {
                    bestFallbackScore = eff;
                    bestFallback = c;
                }
            }
            int chosen = bestFree >= 0 ? bestFree : bestFallback;
            if (chosen >= 0) {
                ConcurrentLinkedQueue<Request<?>> q = r1Queues[chosen];
                Request<?> req = q.poll();
                if (req != null) {
                    activeR1Color = chosen;
                    if (q.isEmpty()) {
                        clearBitIfEmpty(chosen, q);
                    }
                    return req;
                }
                clearBitIfEmpty(chosen, q);
            }
        }
        int start = activeR1Color;
        int rotated = ((mask >>> start) | (mask << (R1_COLORS - start))) & R1_MASK;
        int fallback = -1;
        while (rotated != 0) {
            int off = Integer.numberOfTrailingZeros(rotated);
            rotated &= rotated - 1;
            int c = start + off;
            if (c >= R1_COLORS) {
                c -= R1_COLORS;
            }
            ConcurrentLinkedQueue<Request<?>> q = r1Queues[c];
            if (off == 0) {
                Request<?> req = q.poll();
                if (req != null) {
                    activeR1Color = c;
                    if (q.isEmpty()) {
                        clearBitIfEmpty(c, q);
                    }
                    return req;
                }
                clearBitIfEmpty(c, q);
                continue;
            }
            Request<?> head = q.peek();
            if (head == null) {
                clearBitIfEmpty(c, q);
                continue;
            }
            long key = (((long) head.cx) << 32) | (head.cz & 0xFFFFFFFFL);
            if (stripes[stripeIdx(key)].ownedCount() == 0) {
                Request<?> req = q.poll();
                if (req != null) {
                    activeR1Color = c;
                    if (q.isEmpty()) {
                        clearBitIfEmpty(c, q);
                    }
                    return req;
                }
                clearBitIfEmpty(c, q);
                continue;
            }
            if (fallback < 0) {
                fallback = c;
            }
        }
        if (fallback >= 0) {
            ConcurrentLinkedQueue<Request<?>> q = r1Queues[fallback];
            Request<?> req = q.poll();
            if (req != null) {
                activeR1Color = fallback;
                if (q.isEmpty()) {
                    clearBitIfEmpty(fallback, q);
                }
                return req;
            }
            clearBitIfEmpty(fallback, q);
        }
        return null;
    }

    private static Request<?> pollBand(RadiusBand band) {
        if (band.queued.get() <= 0) {
            return null;
        }
        int count = band.colorCount;
        int start = band.activeColor;
        for (int off = 0; off < count; off++) {
            int c = (start + off) % count;
            Request<?> req = band.queues[c].poll();
            if (req != null) {
                band.queued.decrementAndGet();
                band.activeColor = c;
                return req;
            }
        }
        return null;
    }

    private Request<?> pollNext() {
        RadiusBand[] extras = this.extraBands;
        if (extras == null) {
            return pollR1();
        }
        int total = extras.length + 1;
        int start = activeBandIdx % total;
        for (int off = 0; off < total; off++) {
            int idx = (start + off) % total;
            Request<?> req = idx == 0 ? pollR1() : pollBand(extras[idx - 1]);
            if (req != null) {
                activeBandIdx = idx;
                return req;
            }
        }
        return null;
    }

    private boolean tryClaimPermit() {
        while (true) {
            int cur = activeDispatched.get();
            if (cur >= maxConcurrent()) {
                return false;
            }
            if (activeDispatched.compareAndSet(cur, cur + 1)) {
                return true;
            }
        }
    }

    public <T> CompletableFuture<T> runAsync(int cx, int cz, int radius, Supplier<T> work, Executor exec) {
        int r = Math.max(1, radius);
        RadiusBand band = r == 1 ? null : bandFor(r);
        CompletableFuture<T> fut = new CompletableFuture<>();
        Request<T> req = new Request<>(this, cx, cz, r, color(cx, cz, r), band, work, null, exec, fut);
        submitRequest(req);
        return fut;
    }

    public <T> CompletableFuture<T> runAsyncFuture(int cx, int cz, int radius, Supplier<CompletableFuture<T>> asyncWork, Executor exec) {
        int r = Math.max(1, radius);
        RadiusBand band = r == 1 ? null : bandFor(r);
        CompletableFuture<T> fut = new CompletableFuture<>();
        Request<T> req = new Request<>(this, cx, cz, r, color(cx, cz, r), band, null, asyncWork, exec, fut);
        submitRequest(req);
        return fut;
    }

    private void submitRequest(Request<?> req) {
        if (tryClaimPermit()) {
            int res = tryAcquireOrPark(req);
            if (res == ACQUIRE_OK) {
                dispatchOwned(req);
            } else {
                activeDispatched.decrementAndGet();
                if (hasAnyReady() && (res != ACQUIRE_REENQUEUED || activeDispatched.get() == 0)) {
                    triggerPump();
                }
            }
        } else {
            if (req.wasPending.compareAndSet(false, true)) {
                pendingTasks.incrementAndGet();
            }
            enqueueReady(req);
            triggerPump();
        }
    }

    private int tryAcquireOrPark(Request<?> req) {
        Scratch s = SCRATCH.get();
        int side = (req.radius << 1) + 1;
        int cellCount = side * side;
        s.ensure(cellCount);
        int k = 0;
        for (int x = req.cx - req.radius; x <= req.cx + req.radius; x++) {
            long hi = ((long) x) << 32;
            for (int z = req.cz - req.radius; z <= req.cz + req.radius; z++) {
                long key = hi | (z & 0xFFFFFFFFL);
                s.keys[k] = key;
                s.stripes[k] = stripeIdx(key);
                k++;
            }
        }

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            int acquired = 0;
            long blockerKey = 0L;
            CellStripe blocker = null;
            for (int i = 0; i < cellCount; i++) {
                long key = s.keys[i];
                CellStripe stripe = stripes[s.stripes[i]];
                synchronized (stripe) {
                    int slot = stripe.findSlot(key);
                    if (slot < 0) {
                        stripe.insert(key, req);
                        acquired++;
                    } else if (acquired == 0) {
                        if (req.wasPending.compareAndSet(false, true)) {
                            pendingTasks.incrementAndGet();
                        }
                        stripe.addWaiter(slot, req);
                        return ACQUIRE_PARKED;
                    } else {
                        blockerKey = key;
                        blocker = stripe;
                        break;
                    }
                }
            }
            if (blocker == null) {
                return ACQUIRE_OK;
            }
            releaseKeys(req, s.keys, s.stripes, acquired);
            synchronized (blocker) {
                int slot = blocker.findSlot(blockerKey);
                if (slot >= 0) {
                    if (req.wasPending.compareAndSet(false, true)) {
                        pendingTasks.incrementAndGet();
                    }
                    blocker.addWaiter(slot, req);
                    return ACQUIRE_PARKED;
                }
            }
        }
        if (req.wasPending.compareAndSet(false, true)) {
            pendingTasks.incrementAndGet();
        }
        enqueueReady(req);
        return ACQUIRE_REENQUEUED;
    }

    public CompletableFuture<Void> whenCellFree(int cx, int cz) {
        long key = (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
        CellStripe stripe = stripes[stripeIdx(key)];
        if (stripe.ownedCount() == 0) {
            return COMPLETED;
        }
        synchronized (stripe) {
            int slot = stripe.findSlot(key);
            if (slot < 0) {
                return COMPLETED;
            }
            CompletableFuture<Void> fence = new CompletableFuture<>();
            stripe.addFence(slot, fence);
            return fence;
        }
    }

    private void releaseKeys(Request<?> req, long[] keys, int[] stripeIds, int count) {
        ArrayDeque<Request<?>> waiters = null;
        ArrayDeque<CompletableFuture<Void>> fences = null;
        for (int i = 0; i < count; i++) {
            CellStripe stripe = stripes[stripeIds[i]];
            ArrayDeque<Request<?>> w = null;
            ArrayDeque<CompletableFuture<Void>> f = null;
            synchronized (stripe) {
                int slot = stripe.findSlot(keys[i]);
                if (slot >= 0 && stripe.isOwner(slot, req)) {
                    w = stripe.takeWaiters(slot);
                    f = stripe.takeFences(slot);
                    stripe.removeAt(slot);
                }
            }
            waiters = mergeWaiters(waiters, w);
            fences = mergeFences(fences, f);
        }
        wake(waiters, fences);
    }

    private void releaseCells(Request<?> req) {
        ArrayDeque<Request<?>> waiters = null;
        ArrayDeque<CompletableFuture<Void>> fences = null;
        for (int x = req.cx - req.radius; x <= req.cx + req.radius; x++) {
            long hi = ((long) x) << 32;
            for (int z = req.cz - req.radius; z <= req.cz + req.radius; z++) {
                long key = hi | (z & 0xFFFFFFFFL);
                CellStripe stripe = stripes[stripeIdx(key)];
                ArrayDeque<Request<?>> w = null;
                ArrayDeque<CompletableFuture<Void>> f = null;
                synchronized (stripe) {
                    int slot = stripe.findSlot(key);
                    if (slot >= 0 && stripe.isOwner(slot, req)) {
                        w = stripe.takeWaiters(slot);
                        f = stripe.takeFences(slot);
                        stripe.removeAt(slot);
                    }
                }
                waiters = mergeWaiters(waiters, w);
                fences = mergeFences(fences, f);
            }
        }
        wake(waiters, fences);
    }

    private static ArrayDeque<Request<?>> mergeWaiters(ArrayDeque<Request<?>> dst, ArrayDeque<Request<?>> src) {
        if (src == null || src.isEmpty()) {
            return dst;
        }
        if (dst == null) {
            return src;
        }
        while (!src.isEmpty()) {
            dst.addLast(src.pollFirst());
        }
        return dst;
    }

    private static ArrayDeque<CompletableFuture<Void>> mergeFences(
        ArrayDeque<CompletableFuture<Void>> dst,
        ArrayDeque<CompletableFuture<Void>> src
    ) {
        if (src == null || src.isEmpty()) {
            return dst;
        }
        if (dst == null) {
            return src;
        }
        while (!src.isEmpty()) {
            dst.addLast(src.pollFirst());
        }
        return dst;
    }

    private void wake(ArrayDeque<Request<?>> waiters, ArrayDeque<CompletableFuture<Void>> fences) {
        if (waiters != null) {
            while (!waiters.isEmpty()) {
                enqueueReady(waiters.pollFirst());
            }
        }
        if (fences != null) {
            while (!fences.isEmpty()) {
                fences.pollFirst().complete(null);
            }
        }
    }

    private void dispatchOwned(Request<?> req) {
        try {
            req.exec.execute(req);
        } catch (Throwable t) {
            completed.increment();
            releaseAndPump(req);
            req.future.completeExceptionally(t);
        }
    }

    public void pumpPending() {
        if (hasAnyReady()) {
            triggerPump();
        }
    }

    private void triggerPump() {
        if (activeDispatched.get() >= maxConcurrent() || !hasAnyReady()) {
            return;
        }
        if (pumpWip.getAndIncrement() != 0) {
            return;
        }
        int missed = 1;
        for (;;) {
            int misses = 0;
            int retries = 0;
            while (true) {
                int cur = activeDispatched.get();
                if (cur >= maxConcurrent()) {
                    break;
                }
                Request<?> next = pollNext();
                if (next == null) {
                    break;
                }
                if (!activeDispatched.compareAndSet(cur, cur + 1)) {
                    enqueueReady(next);
                    continue;
                }
                int res = tryAcquireOrPark(next);
                if (res == ACQUIRE_OK) {
                    misses = 0;
                    retries = 0;
                    if (next.wasPending.compareAndSet(true, false)) {
                        pendingTasks.decrementAndGet();
                    }
                    dispatchOwned(next);
                } else {
                    activeDispatched.decrementAndGet();
                    if (res == ACQUIRE_REENQUEUED) {
                        if (activeDispatched.get() == 0 && hasAnyReady()) {
                            if (++retries < 8) {
                                continue;
                            }
                            if (next.exec != null) {
                                try {
                                    next.exec.execute(this::pumpPending);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        break;
                    }
                    if (next.band == null) {
                        activeR1Color = (next.color + 1) % R1_COLORS;
                    } else {
                        next.band.activeColor = (next.color + 1) % next.band.colorCount;
                    }
                    if (++misses >= 32) {
                        if (activeDispatched.get() == 0 && hasAnyReady() && next.exec != null) {
                            try {
                                next.exec.execute(this::pumpPending);
                            } catch (Throwable ignored) {
                            }
                        }
                        break;
                    }
                }
            }
            missed = pumpWip.addAndGet(-missed);
            if (missed == 0) {
                return;
            }
        }
    }

    private void releaseAndPump(Request<?> req) {
        releaseCells(req);
        activeDispatched.decrementAndGet();
        if (req.exec != null && TaskQueue.hasQueued() && TaskQueue.inFlightCount() == 0) {
            TaskQueue.onAreaReleased(req.exec);
        }
        if (hasAnyReady()) {
            triggerPump();
        }
        if (req.exec != null && TaskQueue.hasQueued()) {
            TaskQueue.onAreaReleased(req.exec);
        }
    }
}
