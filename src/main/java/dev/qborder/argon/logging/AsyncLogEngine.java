package dev.qborder.argon.logging;

import dev.qborder.argon.cfg.ArgonLog;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;

public final class AsyncLogEngine {
    private static final String WRAPPER_NAME = "ArgonAsyncQueue";
    private static final long DRAIN_TIMEOUT_MS = 2500L;

    private static final ConcurrentLinkedQueue<LogEvent> QUEUE = new ConcurrentLinkedQueue<>();
    private static final AtomicInteger QUEUED = new AtomicInteger();
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    private static volatile LogFilterRules filters = LogFilterRules.compile();
    private static volatile List<Appender> delegates = List.of();
    private static volatile int capacity = 16384;
    private static volatile Thread worker;
    private static volatile PrintStream origOut;
    private static volatile PrintStream origErr;

    private AsyncLogEngine() {
    }

    public static void refreshFilters() {
        filters = LogFilterRules.compile();
    }

    static boolean shouldDropLine(Level level, String text) {
        return AsyncLogConfig.filterEnabled && AsyncLogConfig.filterSysOut && filters.shouldDropLine(level, text);
    }

    public static boolean isCompatBlocked() {
        try {
            FabricLoader loader = FabricLoader.getInstance();
            return loader.isModLoaded("asynclogger") || loader.isModLoaded("logbegone");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void install() {
        if (!AsyncLogConfig.enabled || isCompatBlocked()) {
            return;
        }
        if (!INSTALLED.compareAndSet(false, true)) {
            refreshFilters();
            return;
        }
        try {
            capacity = Math.clamp(AsyncLogConfig.queueCapacity, 512, 131072);
            filters = LogFilterRules.compile();
            LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
            Configuration config = ctx.getConfiguration();
            LoggerConfig root = config.getRootLogger();
            Map<String, Appender> existing = new LinkedHashMap<>(root.getAppenders());
            if (existing.isEmpty() || existing.containsKey(WRAPPER_NAME)) {
                INSTALLED.set(false);
                return;
            }
            List<Appender> captured = new ArrayList<>(existing.values());
            delegates = captured;
            RUNNING.set(true);
            Thread t = new Thread(AsyncLogEngine::drainLoop, "argon-log-writer");
            t.setDaemon(true);
            t.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
            worker = t;
            t.start();

            AsyncAppender wrapper = new AsyncAppender();
            wrapper.start();
            for (String name : existing.keySet()) {
                root.removeAppender(name);
            }
            root.addAppender(wrapper, Level.ALL, null);
            ctx.updateLoggers();
            installStreams();
            Runtime.getRuntime().addShutdownHook(new Thread(AsyncLogEngine::shutdown, "argon-log-flush"));
            ArgonLog.info("async logging active (queue={}, targets={})", capacity, captured.size());
        } catch (Throwable t) {
            INSTALLED.set(false);
            RUNNING.set(false);
            ArgonLog.warn("async logging install failed ({})", t.getMessage());
        }
    }

    private static void installStreams() {
        if (origOut == null) {
            origOut = System.out;
        }
        if (origErr == null) {
            origErr = System.err;
        }
        if (AsyncLogConfig.redirectSysOut) {
            if (!(System.out instanceof LogPrintStream)) {
                System.setOut(LogPrintStream.redirecting(origOut, "STDOUT", Level.INFO));
                System.setErr(LogPrintStream.redirecting(origErr, "STDERR", Level.ERROR));
            }
        } else if (AsyncLogConfig.filterEnabled && AsyncLogConfig.filterSysOut) {
            if (!(System.out instanceof LogPrintStream)) {
                System.setOut(LogPrintStream.filtering(origOut, Level.INFO));
                System.setErr(LogPrintStream.filtering(origErr, Level.ERROR));
            }
        }
    }

    private static void enqueue(LogEvent event) {
        if (!RUNNING.get()) {
            writeDirect(event);
            return;
        }
        if (QUEUED.get() >= capacity) {
            if (event.getLevel().intLevel() <= Level.WARN.intLevel()) {
                writeDirect(event);
            }
            return;
        }
        LogEvent immutable = event.toImmutable();
        QUEUE.offer(immutable);
        QUEUED.incrementAndGet();
        Thread t = worker;
        if (t != null) {
            LockSupport.unpark(t);
        }
    }

    private static void drainLoop() {
        while (RUNNING.get() || !QUEUE.isEmpty()) {
            LogEvent ev = QUEUE.poll();
            if (ev != null) {
                QUEUED.decrementAndGet();
                dispatch(ev);
                continue;
            }
            if (RUNNING.get()) {
                LockSupport.parkNanos(25_000_000L);
            }
        }
    }

    private static void dispatch(LogEvent event) {
        if (AsyncLogConfig.filterEnabled && filters.shouldDrop(event)) {
            return;
        }
        writeDirect(event);
    }

    private static void writeDirect(LogEvent event) {
        List<Appender> targets = delegates;
        for (int i = 0, n = targets.size(); i < n; i++) {
            Appender app = targets.get(i);
            try {
                if (app.isStarted()) {
                    app.append(event);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void shutdown() {
        if (!RUNNING.compareAndSet(true, false)) {
            return;
        }
        Thread t = worker;
        if (t != null) {
            LockSupport.unpark(t);
            try {
                t.join(DRAIN_TIMEOUT_MS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        LogEvent remaining;
        while ((remaining = QUEUE.poll()) != null) {
            QUEUED.decrementAndGet();
            dispatch(remaining);
        }
    }

    private static final class AsyncAppender extends AbstractAppender {
        private AsyncAppender() {
            super(WRAPPER_NAME, null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            if (event != null) {
                enqueue(event);
            }
        }
    }
}
