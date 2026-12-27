package dev.qborder.argon.cfg;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class FeatureRegistry {
    private static final Map<String, Feature> BY_ID = new LinkedHashMap<>();
    private static final Map<Category, List<Feature>> BY_CATEGORY = new EnumMap<>(Category.class);
    private static final Map<String, List<Feature>> BY_MIXIN = new LinkedHashMap<>();

    static {
        for (Category cat : Category.values()) {
            BY_CATEGORY.put(cat, new ArrayList<>());
        }
    }

    private FeatureRegistry() {
    }

    static void register(final Feature feature) {
        if (BY_ID.containsKey(feature.id())) {
            throw new IllegalStateException("duplicate feature id: " + feature.id());
        }
        BY_ID.put(feature.id(), feature);
        BY_CATEGORY.get(feature.category()).add(feature);
        for (String mixin : feature.mixins()) {
            BY_MIXIN.computeIfAbsent(mixin, ignored -> new ArrayList<>()).add(feature);
        }
    }

    public static List<Feature> all() {
        return Collections.unmodifiableList(new ArrayList<>(BY_ID.values()));
    }

    public static List<Feature> byCategory(final Category category) {
        return Collections.unmodifiableList(BY_CATEGORY.get(category));
    }

    public static @Nullable Feature get(final String id) {
        return BY_ID.get(id);
    }

    public static List<Feature> ownersOfMixin(final String shortMixinName) {
        List<Feature> owners = BY_MIXIN.get(shortMixinName);
        return owners == null ? List.of() : Collections.unmodifiableList(owners);
    }
}
