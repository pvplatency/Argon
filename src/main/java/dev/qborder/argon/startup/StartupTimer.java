package dev.qborder.argon.startup;

import java.lang.management.ManagementFactory;
import java.util.Locale;
import dev.qborder.argon.cfg.ArgonLog;

public final class StartupTimer {
    private static volatile boolean recorded;
    private static volatile String labelText;

    private StartupTimer() {
    }

    public static void recordMenuReady() {
        if (recorded) {
            return;
        }
        recorded = true;
        long millis = ManagementFactory.getRuntimeMXBean().getUptime();
        String formatted = String.format(Locale.ROOT, "%.2f", millis / 1000.0);
        labelText = "Startup: " + formatted + "s";
        ArgonLog.info("ready in {}s", formatted);
    }

    public static String getLabel() {
        return labelText;
    }
}
