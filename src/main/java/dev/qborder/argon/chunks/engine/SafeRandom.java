package dev.qborder.argon.chunks.engine;

import java.util.function.Supplier;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

public final class SafeRandom extends SingleThreadedRandomSource {
    private static final ThreadLocal<SingleThreadedRandomSource> FALLBACK =
        ThreadLocal.withInitial(() -> new SingleThreadedRandomSource(RandomSupport.generateUniqueSeed()));

    private final Supplier<Thread> ownerThread;
    private volatile Thread cachedOwner;

    public SafeRandom(long seed, Supplier<Thread> ownerThread) {
        super(seed);
        this.ownerThread = ownerThread;
    }

    private boolean isOwner() {
        Thread owner = this.cachedOwner;
        if (owner != null) {
            return Thread.currentThread() == owner;
        }
        Supplier<Thread> sup = this.ownerThread;
        if (sup == null) {
            return true;
        }
        owner = sup.get();
        if (owner == null) {
            return true;
        }
        this.cachedOwner = owner;
        return Thread.currentThread() == owner;
    }

    @Override
    public void setSeed(long seed) {
        if (isOwner()) {
            super.setSeed(seed);
        } else {
            FALLBACK.get().setSeed(seed);
        }
    }

    @Override
    public int next(int bits) {
        if (isOwner()) {
            return super.next(bits);
        }
        return FALLBACK.get().next(bits);
    }

    @Override
    public double nextGaussian() {
        if (isOwner()) {
            return super.nextGaussian();
        }
        return FALLBACK.get().nextGaussian();
    }
}
