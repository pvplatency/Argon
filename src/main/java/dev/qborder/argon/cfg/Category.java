package dev.qborder.argon.cfg;

public enum Category {
    GRAPHICS("graphics"),
    WORLD("world"),
    MISC("misc");

    private final String slug;

    Category(final String slug) {
        this.slug = slug;
    }

    public String slug() {
        return this.slug;
    }

    public String langKey() {
        return "argon.category." + this.slug;
    }
}
