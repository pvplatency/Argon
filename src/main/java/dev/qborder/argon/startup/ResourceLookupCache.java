package dev.qborder.argon.startup;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ResourceLookupCache {
    private static final Set<Runnable> CLEAR_HOOKS = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private ResourceLookupCache() {
    }

    public static void registerClearHook(Runnable hook) {
        CLEAR_HOOKS.add(hook);
    }

    public static void clearAll() {
        for (Runnable hook : CLEAR_HOOKS) {
            hook.run();
        }
    }
}
