package dev.qborder.argon.logging;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.Locale;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

final class LogPrintStream extends PrintStream {
    private static final OutputStream SINK = new OutputStream() {
        @Override
        public void write(int b) {
        }
    };

    private final PrintStream fallback;
    private final Logger logger;
    private final Level level;
    private final boolean redirect;
    private final ThreadLocal<StringBuilder> lineBuf = ThreadLocal.withInitial(StringBuilder::new);
    private final ThreadLocal<Integer> formatDepth = ThreadLocal.withInitial(() -> 0);

    private LogPrintStream(PrintStream fallback, String loggerName, Level level, boolean redirect) {
        super(SINK);
        this.fallback = fallback;
        this.logger = redirect ? LogManager.getLogger(loggerName) : null;
        this.level = level;
        this.redirect = redirect;
    }

    static LogPrintStream redirecting(PrintStream original, String loggerName, Level level) {
        return new LogPrintStream(original, loggerName, level, true);
    }

    static LogPrintStream filtering(PrintStream original, Level level) {
        return new LogPrintStream(original, null, level, false);
    }

    private void emit(String text, boolean newline) {
        String s = String.valueOf(text);
        if (redirect) {
            int depth = formatDepth.get();
            if (depth > 0) {
                lineBuf.get().append(s);
                return;
            }
            if (newline && s.isEmpty()) {
                StringBuilder buf = lineBuf.get();
                if (buf.length() == 0) {
                    return;
                }
                String flushed = buf.toString();
                buf.setLength(0);
                if (!AsyncLogEngine.shouldDropLine(level, flushed)) {
                    logger.log(level, flushed);
                }
                return;
            }
            if (!newline) {
                lineBuf.get().append(s);
                return;
            }
            StringBuilder buf = lineBuf.get();
            String msg;
            if (buf.length() > 0) {
                buf.append(s);
                msg = buf.toString();
                buf.setLength(0);
            } else {
                msg = s;
            }
            if (!AsyncLogEngine.shouldDropLine(level, msg)) {
                logger.log(level, msg);
            }
            return;
        }
        if (AsyncLogEngine.shouldDropLine(level, s)) {
            return;
        }
        if (newline) {
            fallback.println(s);
        } else {
            fallback.print(s);
        }
    }

    @Override
    public void print(String s) {
        emit(s, false);
    }

    @Override
    public void println() {
        emit("", true);
    }

    @Override
    public void println(String s) {
        emit(s, true);
    }

    @Override
    public void print(boolean b) {
        emit(String.valueOf(b), false);
    }

    @Override
    public void print(char c) {
        emit(String.valueOf(c), false);
    }

    @Override
    public void print(int i) {
        emit(String.valueOf(i), false);
    }

    @Override
    public void print(long l) {
        emit(String.valueOf(l), false);
    }

    @Override
    public void print(float f) {
        emit(String.valueOf(f), false);
    }

    @Override
    public void print(double d) {
        emit(String.valueOf(d), false);
    }

    @Override
    public void print(char[] s) {
        emit(String.valueOf(s), false);
    }

    @Override
    public void print(Object obj) {
        emit(String.valueOf(obj), false);
    }

    @Override
    public void println(boolean x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(char x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(int x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(long x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(float x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(double x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(char[] x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public void println(Object x) {
        emit(String.valueOf(x), true);
    }

    @Override
    public PrintStream format(Locale l, String format, Object... args) {
        if (!redirect) {
            return super.format(l, format, args);
        }
        formatDepth.set(formatDepth.get() + 1);
        try {
            return super.format(l, format, args);
        } finally {
            int next = formatDepth.get() - 1;
            formatDepth.set(next);
            if (next == 0) {
                flushLine();
            }
        }
    }

    @Override
    public PrintStream format(String format, Object... args) {
        if (!redirect) {
            return super.format(format, args);
        }
        formatDepth.set(formatDepth.get() + 1);
        try {
            return super.format(format, args);
        } finally {
            int next = formatDepth.get() - 1;
            formatDepth.set(next);
            if (next == 0) {
                flushLine();
            }
        }
    }

    private void flushLine() {
        StringBuilder buf = lineBuf.get();
        if (buf.length() == 0) {
            return;
        }
        String msg = buf.toString();
        buf.setLength(0);
        if (!AsyncLogEngine.shouldDropLine(level, msg)) {
            logger.log(level, msg);
        }
    }
}
