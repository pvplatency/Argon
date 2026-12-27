package dev.qborder.argon.bundle;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ArgonBundleMixinPlugin implements IMixinConfigPlugin {
    private static final String MANIFEST_PATH = "/META-INF/argon/manifest.properties";
    private static final String INNER_MIXIN_CONFIG = "argon.mixins.json";
    private static final String INNER_PLUGIN_CLASS = "dev.qborder.argon.mixin.ArgonMixinPlugin";

    private static boolean bootstrapped = false;
    private static List<String> cachedMixins = List.of();
    private static IMixinConfigPlugin cachedDelegate;

    @Override
    public void onLoad(String mixinPackage) {
        if (bootstrapped) {
            return;
        }
        String mcVersion = detectMinecraftVersion();
        Properties manifest = loadManifest();
        String entry = resolveEntry(manifest, mcVersion);
        if (entry == null) {
            throw new IllegalStateException(
                "[argon] unsupported minecraft version: " + mcVersion
                    + " (bundled: " + manifest.getProperty("versions", "none") + ")"
            );
        }

        String resourcePath = manifest.getProperty("jar." + entry);
        String expectedSha = manifest.getProperty("sha256." + entry);
        if (resourcePath == null || expectedSha == null || resourcePath.isBlank() || expectedSha.isBlank()) {
            throw new IllegalStateException("[argon] corrupt bundle manifest for version " + entry);
        }

        Path runtimeJar = extractAndVerify(entry, resourcePath, expectedSha);
        cachedMixins = readClientMixins(runtimeJar);
        FabricLauncherBase.getLauncher().addToClassPath(runtimeJar);

        IMixinConfigPlugin delegate = instantiateDelegate();
        delegate.onLoad(mixinPackage);
        cachedDelegate = delegate;
        bootstrapped = true;
    }

    private static List<String> readClientMixins(Path runtimeJar) {
        List<String> list = new ArrayList<>();
        try (JarFile jar = new JarFile(runtimeJar.toFile())) {
            JarEntry entry = jar.getJarEntry(INNER_MIXIN_CONFIG);
            if (entry == null) {
                throw new IllegalStateException("[argon] missing " + INNER_MIXIN_CONFIG + " in " + runtimeJar);
            }
            try (InputStreamReader reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray client = root.getAsJsonArray("client");
                if (client != null) {
                    for (JsonElement el : client) {
                        list.add(el.getAsString());
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("[argon] failed reading " + INNER_MIXIN_CONFIG + " from " + runtimeJar, e);
        }
        return List.copyOf(list);
    }

    private static IMixinConfigPlugin instantiateDelegate() {
        try {
            Class<?> cls = Class.forName(INNER_PLUGIN_CLASS, true, ArgonBundleMixinPlugin.class.getClassLoader());
            return (IMixinConfigPlugin) cls.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("[argon] failed loading " + INNER_PLUGIN_CLASS, e);
        }
    }

    private static String detectMinecraftVersion() {
        ModContainer mc = FabricLoader.getInstance()
            .getModContainer("minecraft")
            .orElseThrow(() -> new IllegalStateException("[argon] minecraft mod container not found"));
        return mc.getMetadata().getVersion().getFriendlyString();
    }

    private static Properties loadManifest() {
        Properties props = new Properties();
        try (InputStream in = ArgonBundleMixinPlugin.class.getResourceAsStream(MANIFEST_PATH)) {
            if (in == null) {
                throw new IllegalStateException("[argon] missing " + MANIFEST_PATH);
            }
            props.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("[argon] failed reading bundle manifest", e);
        }
        return props;
    }

    private static String resolveEntry(Properties manifest, String mcVersion) {
        if (manifest.getProperty("jar." + mcVersion) != null) {
            return mcVersion;
        }
        String versions = manifest.getProperty("versions", "");
        String best = null;
        for (String raw : versions.split(",")) {
            String candidate = raw.trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (mcVersion.startsWith(candidate + ".") || mcVersion.startsWith(candidate + "-")) {
                if (best == null || candidate.length() > best.length()) {
                    best = candidate;
                }
            }
        }
        return best;
    }

    private static Path extractAndVerify(String version, String resourcePath, String expectedSha) {
        String shortSha = expectedSha.length() >= 8 ? expectedSha.substring(0, 8) : expectedSha;
        Path runtimeDir = FabricLoader.getInstance().getGameDir().resolve(".argon").resolve("runtime");
        Path targetJar = runtimeDir.resolve("argon-" + version + "-" + shortSha + ".jar");

        try {
            Files.createDirectories(runtimeDir);
            if (Files.isRegularFile(targetJar) && expectedSha.equalsIgnoreCase(sha256File(targetJar))) {
                cleanupStale(runtimeDir, version, targetJar);
                return targetJar;
            }

            Path tmpFile = runtimeDir.resolve("argon-" + version + "-" + shortSha + ".jar.tmp");
            String actualSha;
            try (InputStream in = ArgonBundleMixinPlugin.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    throw new IllegalStateException("[argon] missing bundled jar: " + resourcePath);
                }
                MessageDigest digest = newSha256();
                try (DigestInputStream din = new DigestInputStream(in, digest)) {
                    Files.copy(din, tmpFile, StandardCopyOption.REPLACE_EXISTING);
                }
                actualSha = HexFormat.of().formatHex(digest.digest());
            }

            if (!expectedSha.equalsIgnoreCase(actualSha)) {
                Files.deleteIfExists(tmpFile);
                throw new IllegalStateException(
                    "[argon] checksum mismatch for " + version
                        + " (expected " + expectedSha + ", got " + actualSha + ")"
                );
            }

            try {
                Files.move(tmpFile, targetJar, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmpFile, targetJar, StandardCopyOption.REPLACE_EXISTING);
            }

            cleanupStale(runtimeDir, version, targetJar);
            return targetJar;
        } catch (IOException e) {
            throw new IllegalStateException("[argon] failed extracting runtime jar for " + version, e);
        }
    }

    private static void cleanupStale(Path runtimeDir, String version, Path keep) {
        String prefix = "argon-" + version + "-";
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(runtimeDir, prefix + "*.jar")) {
            for (Path candidate : stream) {
                if (!candidate.equals(keep)) {
                    try {
                        Files.deleteIfExists(candidate);
                    } catch (IOException ignored) {
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static String sha256File(Path file) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream in = Files.newInputStream(file);
             DigestInputStream din = new DigestInputStream(in, digest)) {
            byte[] buf = new byte[8192];
            while (din.read(buf) != -1) {
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("[argon] SHA-256 unavailable", e);
        }
    }

    @Override
    public String getRefMapperConfig() {
        return cachedDelegate != null ? cachedDelegate.getRefMapperConfig() : null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return cachedDelegate == null || cachedDelegate.shouldApplyMixin(targetClassName, mixinClassName);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        if (cachedDelegate != null) {
            cachedDelegate.acceptTargets(myTargets, otherTargets);
        }
    }

    @Override
    public List<String> getMixins() {
        return cachedMixins;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (cachedDelegate != null) {
            cachedDelegate.preApply(targetClassName, targetClass, mixinClassName, mixinInfo);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (cachedDelegate != null) {
            cachedDelegate.postApply(targetClassName, targetClass, mixinClassName, mixinInfo);
        }
    }
}
