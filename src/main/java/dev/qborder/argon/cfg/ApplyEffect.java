package dev.qborder.argon.cfg;

import java.util.Locale;

public enum ApplyEffect {
    INSTANT(0xFF42E066),
    RELOAD_CHUNKS(0xFFFFD700),
    RESTART_GAME(0xFFFF6B00);

    private final int color;

    ApplyEffect(final int color) {
        this.color = color;
    }

    public int color() {
        return this.color;
    }

    public String langKey() {
        return "argon.effect." + this.name().toLowerCase(Locale.ROOT);
    }
}
