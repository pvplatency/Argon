package dev.qborder.argon.entity;

import java.util.Iterator;
import java.util.NoSuchElementException;

public final class SingleElementIterator implements Iterator<Object> {
    private Object item;
    private boolean hasNext;

    public void reset(Object item) {
        this.item = item;
        this.hasNext = true;
    }

    public void resetEmpty() {
        this.item = null;
        this.hasNext = false;
    }

    @Override
    public boolean hasNext() {
        return this.hasNext;
    }

    @Override
    public Object next() {
        if (!this.hasNext) {
            throw new NoSuchElementException();
        }
        Object value = this.item;
        this.item = null;
        this.hasNext = false;
        return value;
    }
}
