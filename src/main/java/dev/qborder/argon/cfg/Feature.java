package dev.qborder.argon.cfg;

import java.util.List;
import java.util.Objects;

public final class Feature {
    @FunctionalInterface
    public interface ChangeListener {
        void onChange(boolean enabled);
    }

    private final String id;
    private final Category category;
    private final boolean defaultVal;
    private final ApplyEffect effect;
    private final OptionImpact impact;
    private final FeatureBadge badge;
    private final List<String> mixins;
    private final ChangeListener listener;
    private boolean enabled;

    private Feature(final Builder b) {
        this.id = b.id;
        this.category = b.category;
        this.defaultVal = b.defaultVal;
        this.effect = b.effect;
        this.impact = b.impact;
        this.badge = b.badge;
        this.mixins = List.copyOf(b.mixins);
        this.listener = b.listener;
        this.enabled = b.defaultVal;
    }

    public static Builder define(final String id, final Category category) {
        return new Builder(id, category);
    }

    public String id() {
        return this.id;
    }

    public Category category() {
        return this.category;
    }

    public String nameKey() {
        return "argon.feature." + this.id;
    }

    public String descKey() {
        return "argon.feature." + this.id + ".desc";
    }

    public String summaryKey() {
        return "argon.feature." + this.id + ".summary";
    }

    public boolean defaultVal() {
        return this.defaultVal;
    }

    public boolean needsRestart() {
        return this.effect == ApplyEffect.RESTART_GAME;
    }

    public ApplyEffect effect() {
        return this.effect;
    }

    public OptionImpact impact() {
        return this.impact;
    }

    public FeatureBadge badge() {
        return this.badge;
    }

    public List<String> mixins() {
        return this.mixins;
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public void setEnabled(final boolean value) {
        if (this.enabled == value) {
            return;
        }
        this.enabled = value;
        if (this.listener != null) {
            this.listener.onChange(value);
        }
    }

    public void applyLoaded(final boolean value) {
        this.enabled = value;
        if (this.listener != null) {
            this.listener.onChange(value);
        }
    }

    public void reset() {
        this.setEnabled(this.defaultVal);
    }

    public static final class Builder {
        private final String id;
        private final Category category;
        private boolean defaultVal = true;
        private ApplyEffect effect = ApplyEffect.INSTANT;
        private OptionImpact impact = OptionImpact.VARIES;
        private FeatureBadge badge = FeatureBadge.NONE;
        private List<String> mixins = List.of();
        private ChangeListener listener;

        private Builder(final String id, final Category category) {
            this.id = Objects.requireNonNull(id, "id");
            this.category = Objects.requireNonNull(category, "category");
        }

        public Builder defaultVal(final boolean value) {
            this.defaultVal = value;
            return this;
        }

        public Builder needsRestart() {
            this.effect = ApplyEffect.RESTART_GAME;
            return this;
        }

        public Builder effect(final ApplyEffect effect) {
            this.effect = Objects.requireNonNull(effect, "effect");
            return this;
        }

        public Builder impact(final OptionImpact impact) {
            this.impact = Objects.requireNonNull(impact, "impact");
            return this;
        }

        public Builder badge(final FeatureBadge badge) {
            this.badge = Objects.requireNonNull(badge, "badge");
            return this;
        }

        public Builder mixins(final String... mixinNames) {
            this.mixins = List.of(mixinNames);
            return this;
        }

        public Builder onChange(final ChangeListener listener) {
            this.listener = listener;
            return this;
        }

        public Feature register() {
            Feature feature = new Feature(this);
            FeatureRegistry.register(feature);
            return feature;
        }
    }
}
