package dev.qborder.argon.advancement;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

public final class TriggerIndex<L, K> {
    private final Function<L, Keys<K>> classifier;
    private final Map<L, Keys<K>> entries = new HashMap<>();
    private final Map<Object, Object> buckets = new HashMap<>();
    private final Set<L> generic = new LinkedHashSet<>();
    private final Set<L> checkOnce = new LinkedHashSet<>();

    public TriggerIndex(Function<L, Keys<K>> classifier) {
        this.classifier = classifier;
    }

    public void add(L listener) {
        if (this.entries.containsKey(listener)) {
            return;
        }
        Keys<K> keys;
        try {
            keys = this.classifier.apply(listener);
        } catch (RuntimeException e) {
            keys = null;
        }
        if (keys == null) {
            keys = Keys.generic();
        }
        this.entries.put(listener, keys);
        if (keys.keys == null) {
            this.generic.add(listener);
            return;
        }
        for (Object key : keys.keys) {
            Object bucket = this.buckets.get(key);
            if (bucket == null) {
                this.buckets.put(key, listener);
            } else if (bucket instanceof Bucket many) {
                many.add(listener);
            } else {
                this.buckets.put(key, new Bucket(bucket, listener));
            }
        }
        if (keys.checkOnceUnkeyed) {
            this.checkOnce.add(listener);
        }
    }

    public void remove(L listener) {
        Keys<K> keys = this.entries.remove(listener);
        if (keys == null) {
            return;
        }
        if (keys.keys == null) {
            this.generic.remove(listener);
            return;
        }
        for (Object key : keys.keys) {
            Object bucket = this.buckets.get(key);
            if (bucket instanceof Bucket many) {
                many.remove(listener);
                if (many.size() == 1) {
                    this.buckets.put(key, many.get(0));
                } else if (many.isEmpty()) {
                    this.buckets.remove(key);
                }
            } else if (bucket != null && bucket.equals(listener)) {
                this.buckets.remove(key);
            }
        }
        this.checkOnce.remove(listener);
    }

    @SuppressWarnings("unchecked")
    public void forEachCandidate(K key, Consumer<L> visitor) {
        for (L listener : this.generic) {
            visitor.accept(listener);
        }

        boolean recheck = !this.checkOnce.isEmpty();
        if (recheck) {
            for (L listener : this.checkOnce) {
                visitor.accept(listener);
            }
        }

        Object bucket = key == null ? null : this.buckets.get(key);
        if (bucket instanceof Bucket many) {
            for (int i = 0, size = many.size(); i < size; i++) {
                L listener = (L) many.get(i);
                if (!recheck || !this.checkOnce.contains(listener)) {
                    visitor.accept(listener);
                }
            }
        } else if (bucket != null) {
            L listener = (L) bucket;
            if (!recheck || !this.checkOnce.contains(listener)) {
                visitor.accept(listener);
            }
        }

        if (recheck) {
            this.checkOnce.clear();
        }
    }

    public int size() {
        return this.entries.size();
    }

    public static final class Keys<K> {
        private static final Keys<Object> GENERIC = new Keys<>(null, false);
        final Object[] keys;
        final boolean checkOnceUnkeyed;

        private Keys(Object[] keys, boolean checkOnceUnkeyed) {
            this.keys = keys;
            this.checkOnceUnkeyed = checkOnceUnkeyed;
        }

        @SuppressWarnings("unchecked")
        public static <K> Keys<K> generic() {
            return (Keys<K>) GENERIC;
        }

        public static <K> Keys<K> of(Collection<K> keys) {
            return new Keys<>(keys.toArray(), false);
        }

        public static <K> Keys<K> ofCheckOnce(Collection<K> keys) {
            return new Keys<>(keys.toArray(), true);
        }
    }

    private static final class Bucket extends ArrayList<Object> {
        Bucket(Object first, Object second) {
            super(4);
            this.add(first);
            this.add(second);
        }
    }
}
