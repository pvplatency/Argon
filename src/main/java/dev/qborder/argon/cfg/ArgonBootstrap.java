package dev.qborder.argon.cfg;

import java.io.IOException;

public final class ArgonBootstrap {
    private static boolean initialized;

    private ArgonBootstrap() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            ArgonPaths.ensureDirs();
        } catch (IOException e) {
            ArgonLog.warn("failed creating .argon dirs ({})", e.getMessage());
        }
        UiConfig.load();
        ArgonFeatures.registerAll();
        ConfigStore.loadAll();
    }
}
