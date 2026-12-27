package dev.qborder.argon.advancement;

import dev.qborder.argon.ArgonClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Pattern;

public final class AdvancementFilter {
    private AdvancementFilter() {
    }

    public static <K, V> Map<K, V> filter(Map<K, V> advancements) {
        if (!AdvancementConfig.isActive()) {
            return advancements;
        }
        boolean removeRecipes = AdvancementConfig.shouldDisableRecipeAdvancements();
        List<Pattern> patterns = compile(AdvancementConfig.getDisabledAdvancements());
        if (!removeRecipes && patterns.isEmpty()) {
            return advancements;
        }

        Map<K, V> kept = new LinkedHashMap<>(advancements.size());
        int recipes = 0;
        int matched = 0;

        for (Entry<K, V> entry : advancements.entrySet()) {
            String id = String.valueOf(entry.getKey());
            if (removeRecipes && isRecipeAdvancement(id)) {
                recipes++;
                continue;
            }
            if (matchesAny(patterns, id)) {
                matched++;
                continue;
            }
            kept.put(entry.getKey(), entry.getValue());
        }

        int total = recipes + matched;
        if (total > 0) {
            ArgonClient.LOG.info("[Argon] disabled {} advancements ({} recipe, {} pattern)", total, recipes, matched);
        }
        return kept;
    }

    static boolean isRecipeAdvancement(String id) {
        int colon = id.indexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;
        return path.startsWith("recipes/") && !path.equals("recipes/root");
    }

    private static boolean matchesAny(List<Pattern> patterns, String id) {
        for (int i = 0, n = patterns.size(); i < n; i++) {
            if (patterns.get(i).matcher(id).matches()) {
                return true;
            }
        }
        return false;
    }

    static List<Pattern> compile(List<String> globs) {
        List<Pattern> out = new ArrayList<>();
        for (String raw : globs) {
            if (raw == null) {
                continue;
            }
            String glob = raw.trim();
            if (glob.isEmpty()) {
                continue;
            }
            if (glob.indexOf(':') < 0) {
                glob = "minecraft:" + glob;
            }
            String[] parts = glob.split("\\*", -1);
            StringBuilder regex = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    regex.append(".*");
                }
                regex.append(Pattern.quote(parts[i]));
            }
            out.add(Pattern.compile(regex.toString()));
        }
        return out;
    }
}
