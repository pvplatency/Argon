package dev.qborder.argon.cfg;

import java.util.Locale;

public enum OptionImpact {
    LOW(0xFF42E066),
    MEDIUM(0xFFFFD700),
    HIGH(0xFFFF6B00),
    VARIES(0xFF8A8A8A),
    NONE(0xFF666666);

    private final int color;

    OptionImpact(final int color) {
        this.color = color;
    }

    public int color() {
        return this.color;
    }

    public String langKey() {
        return "argon.impact." + this.name().toLowerCase(Locale.ROOT);
    }
}
