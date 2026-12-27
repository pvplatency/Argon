package dev.qborder.argon.cfg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class ArgonPaths {
    public static final Path ROOT = FabricLoader.getInstance().getGameDir().resolve(".argon");
    public static final Path SETTINGS = ROOT.resolve("settings");
    public static final Path PROFILES = ROOT.resolve("profiles");
    public static final Path BACKUPS = ROOT.resolve("backups");

    private ArgonPaths() {
    }

    public static Path settingsFile(final Category category) {
        return SETTINGS.resolve(category.slug() + ".json");
    }

    public static Path profileFile(final String name) {
        return PROFILES.resolve(name + ".json");
    }

    public static void ensureDirs() throws IOException {
        Files.createDirectories(SETTINGS);
        Files.createDirectories(PROFILES);
        Files.createDirectories(BACKUPS);
    }
}
