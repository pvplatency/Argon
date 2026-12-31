package dev.qborder.argon.cfg;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ArgonLog {
    private static final Logger INFO_LOG = LoggerFactory.getLogger("Argon/INFO");
    private static final Logger DEV_LOG = LoggerFactory.getLogger("Argon/DEV");

    private ArgonLog() {
    }

    public static void info(final String msg, final Object... args) {
        INFO_LOG.info(msg, args);
    }

    public static void debug(final String msg, final Object... args) {
        if (UiConfig.debugLogs) {
            DEV_LOG.info(msg, args);
        }
    }

    public static void warn(final String msg, final Object... args) {
        INFO_LOG.warn(msg, args);
    }

    public static void error(final String msg, final Object... args) {
        INFO_LOG.error(msg, args);
    }

    public static void dev(final String msg, final Object... args) {
        if (UiConfig.debugLogs) {
            DEV_LOG.info(msg, args);
        }
    }

    public static void devWarn(final String msg, final Object... args) {
        if (UiConfig.debugLogs) {
            DEV_LOG.warn(msg, args);
        }
    }

    public static boolean isDevEnabled() {
        return UiConfig.debugLogs;
    }
}
