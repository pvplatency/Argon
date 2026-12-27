package dev.qborder.argon.cfg;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ConfigRegistry {
    public interface Module {
        String id();
        void load();
        void reload();
        void save();
        void resetDefaults();
        boolean isDirty();
    }

    private static final Map<String, Module> MODULES = new LinkedHashMap<>();

    private ConfigRegistry() {
    }

    public static synchronized void register(final Module module) {
        MODULES.put(module.id(), module);
    }

    public static synchronized List<Module> all() {
        return Collections.unmodifiableList(new ArrayList<>(MODULES.values()));
    }

    public static void loadAll() {
        for (Module module : all()) {
            module.load();
        }
    }

    public static void reloadAll() {
        for (Module module : all()) {
            module.reload();
        }
    }

    public static void saveAll() {
        for (Module module : all()) {
            module.save();
        }
    }

    public static void resetAll() {
        for (Module module : all()) {
            module.resetDefaults();
            module.save();
        }
    }

    public static boolean anyDirty() {
        for (Module module : all()) {
            if (module.isDirty()) {
                return true;
            }
        }
        return false;
    }
}
