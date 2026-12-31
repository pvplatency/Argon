package dev.qborder.argon.logging;

import dev.qborder.argon.cfg.ArgonLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;

final class LogFilterRules {
    private static final LogFilterRules EMPTY = new LogFilterRules(new Level[0], new String[0], new String[0], new Pattern[0]);

    private final Level[] levels;
    private final String[] loggers;
    private final String[] substrings;
    private final Pattern[] regexes;

    private LogFilterRules(Level[] levels, String[] loggers, String[] substrings, Pattern[] regexes) {
        this.levels = levels;
        this.loggers = loggers;
        this.substrings = substrings;
        this.regexes = regexes;
    }

    static LogFilterRules compile() {
        if (!AsyncLogConfig.filterEnabled) {
            return EMPTY;
        }
        List<Level> levelList = new ArrayList<>();
        for (String name : AsyncLogConfig.blockedLevels) {
            try {
                levelList.add(Level.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                ArgonLog.warn("invalid log filter level {}, ignoring", name);
            }
        }
        List<String> subList = new ArrayList<>(AsyncLogConfig.blockedSubstrings.size());
        for (String sub : AsyncLogConfig.blockedSubstrings) {
            subList.add(sub.toLowerCase(Locale.ROOT));
        }
        List<Pattern> patList = new ArrayList<>();
        for (String raw : AsyncLogConfig.blockedRegexes) {
            try {
                patList.add(Pattern.compile(raw));
            } catch (PatternSyntaxException e) {
                ArgonLog.warn("invalid log filter regex {}, ignoring ({})", raw, e.getMessage());
            }
        }
        return new LogFilterRules(
            levelList.toArray(new Level[0]),
            AsyncLogConfig.blockedLoggers.toArray(new String[0]),
            subList.toArray(new String[0]),
            patList.toArray(new Pattern[0])
        );
    }

    boolean isEmpty() {
        return levels.length == 0 && loggers.length == 0 && substrings.length == 0 && regexes.length == 0;
    }

    boolean shouldDrop(LogEvent event) {
        if (isEmpty()) {
            return false;
        }
        if (matchesLevel(event.getLevel()) || matchesLogger(event.getLoggerName())) {
            return true;
        }
        if (substrings.length == 0 && regexes.length == 0) {
            return false;
        }
        String formatted = event.getMessage() == null ? null : event.getMessage().getFormattedMessage();
        return matchesMessage(formatted);
    }

    boolean shouldDropLine(Level level, String text) {
        if (isEmpty()) {
            return false;
        }
        return matchesLevel(level) || matchesMessage(text);
    }

    private boolean matchesLevel(Level level) {
        for (int i = 0; i < levels.length; i++) {
            if (level == levels[i]) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesLogger(String name) {
        if (name == null) {
            return false;
        }
        for (int i = 0; i < loggers.length; i++) {
            if (name.equals(loggers[i])) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesMessage(String msg) {
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        if (substrings.length > 0) {
            String lower = msg.toLowerCase(Locale.ROOT);
            for (int i = 0; i < substrings.length; i++) {
                if (lower.contains(substrings[i])) {
                    return true;
                }
            }
        }
        for (int i = 0; i < regexes.length; i++) {
            if (regexes[i].matcher(msg).find()) {
                return true;
            }
        }
        return false;
    }
}
