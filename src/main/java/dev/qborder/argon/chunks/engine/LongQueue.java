package dev.qborder.argon.chunks.engine;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import java.util.NoSuchElementException;

public final class LongQueue extends LongArrayFIFOQueue {
    private static final int MAX_RETAINED_CAPACITY = 65_536;
    private final int minCapacity;

    public LongQueue(int minCapacity) {
        super(Math.max(64, minCapacity));
        this.minCapacity = Math.max(64, minCapacity);
    }

    @Override
    public long dequeueLong() {
        if (this.start == this.end) {
            throw new NoSuchElementException();
        }
        long val = this.array[this.start];
        if (++this.start == this.length) {
            this.start = 0;
        }
        if (this.start == this.end && this.length > MAX_RETAINED_CAPACITY) {
            this.array = new long[this.minCapacity];
            this.length = this.minCapacity;
            this.start = 0;
            this.end = 0;
        }
        return val;
    }

    @Override
    public long dequeueLastLong() {
        if (this.start == this.end) {
            throw new NoSuchElementException();
        }
        if (this.end == 0) {
            this.end = this.length;
        }
        long val = this.array[--this.end];
        if (this.start == this.end && this.length > MAX_RETAINED_CAPACITY) {
            this.array = new long[this.minCapacity];
            this.length = this.minCapacity;
            this.start = 0;
            this.end = 0;
        }
        return val;
    }
}
