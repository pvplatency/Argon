package dev.qborder.argon.text;

import dev.qborder.argon.ArgonClient;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;

final class TextCompat {
    private static final boolean POLYDIUM_LOADED = FabricLoader.getInstance().isModLoaded("polydium");
    private static final boolean SCIOPHOBIA_LOADED = FabricLoader.getInstance().isModLoaded("sciophobia");

    private static volatile boolean sciophobiaChecked;
    private static volatile Object sciophobiaConfig;
    private static volatile Method scioHidden;
    private static volatile Method scioAlternate;
    private static volatile Method scioFull;
    private static volatile Method scioForced;
    private static volatile boolean sciophobiaBroken;

    private static volatile boolean polydiumChecked;
    private static volatile Method polydiumGeneration;
    private static volatile boolean polydiumBroken;

    private TextCompat() {
    }

    static int polydiumGeneration() {
        if (!POLYDIUM_LOADED || polydiumBroken) {
            return 0;
        }
        if (!polydiumChecked) {
            resolvePolydium();
        }
        Method m = polydiumGeneration;
        if (m == null) {
            return 0;
        }
        try {
            return (int) m.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            polydiumBroken = true;
            ArgonClient.LOG.warn("[Argon] polydium generation check failed, disabling hook", e);
            return 0;
        }
    }

    static boolean sciophobiaIsDefault() {
        if (!SCIOPHOBIA_LOADED || sciophobiaBroken) {
            return true;
        }
        if (!sciophobiaChecked) {
            resolveSciophobia();
        }
        Object cfg = sciophobiaConfig;
        if (cfg == null) {
            return false;
        }
        try {
            boolean hidden = (boolean) scioHidden.invoke(cfg);
            boolean alternate = (boolean) scioAlternate.invoke(cfg);
            boolean full = (boolean) scioFull.invoke(cfg);
            boolean forced = (boolean) scioForced.invoke(cfg);
            return !(hidden || alternate || full || forced);
        } catch (ReflectiveOperationException | RuntimeException e) {
            sciophobiaBroken = true;
            ArgonClient.LOG.warn("[Argon] sciophobia shadow check failed, disabling baked text colors", e);
            return false;
        }
    }

    private static synchronized void resolvePolydium() {
        if (polydiumChecked) {
            return;
        }
        polydiumChecked = true;
        try {
            Class<?> cls = Class.forName("org.polyfrost.polydium.api.PolydiumText");
            polydiumGeneration = cls.getMethod("generation");
        } catch (ReflectiveOperationException | LinkageError e) {
            polydiumBroken = true;
            ArgonClient.LOG.warn("[Argon] polydium api unavailable, skipping generation sync", e);
        }
    }

    private static synchronized void resolveSciophobia() {
        if (sciophobiaChecked) {
            return;
        }
        sciophobiaChecked = true;
        try {
            Class<?> cls = Class.forName("dev.microcontrollers.sciophobia.Sciophobia");
            Field cfgField = cls.getField("CONFIG");
            Object cfg = cfgField.get(null);
            if (cfg == null) {
                sciophobiaBroken = true;
                return;
            }
            Class<?> cfgClass = cfg.getClass();
            scioHidden = cfgClass.getMethod("isHidden");
            scioAlternate = cfgClass.getMethod("isAlternate");
            scioFull = cfgClass.getMethod("isFull");
            scioForced = cfgClass.getMethod("isForced");
            sciophobiaConfig = cfg;
        } catch (ReflectiveOperationException | LinkageError e) {
            sciophobiaBroken = true;
            ArgonClient.LOG.warn("[Argon] sciophobia config unavailable, disabling baked text colors", e);
        }
    }
}
