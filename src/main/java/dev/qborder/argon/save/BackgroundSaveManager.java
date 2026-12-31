package dev.qborder.argon.save;

import dev.qborder.argon.cfg.ArgonLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.apache.commons.io.FileUtils;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public final class BackgroundSaveManager {
    public interface ServerAccess {
        LevelStorageSource.LevelStorageAccess argon$getStorageSource();

        void argon$setRunning(boolean running);
    }

    public interface SessionAccess {
        boolean argon$isLockValid();

        Path argon$getPath();
    }

    public interface ClientAccess {
        void argon$renderFrame(boolean advanceLevel);
    }

    public static final class Entry {
        public final IntegratedServer server;
        public final LevelStorageSource.LevelStorageAccess session;
        public final Path path;
        public final long startedNs = System.nanoTime();
        public volatile boolean deleted;

        private Entry(IntegratedServer server, LevelStorageSource.LevelStorageAccess session, Path path) {
            this.server = server;
            this.session = session;
            this.path = path;
        }

        public String elapsedLabel() {
            long sec = Math.round((System.nanoTime() - this.startedNs) / 1.0e9);
            return sec < 60 ? sec + "s" : (sec / 60) + "m " + (sec % 60) + "s";
        }
    }

    private static final Map<IntegratedServer, Entry> BY_SERVER = new ConcurrentHashMap<>();
    private static final Map<LevelStorageSource.LevelStorageAccess, Entry> BY_SESSION = new ConcurrentHashMap<>();
    private static final Map<Path, Entry> BY_PATH = new ConcurrentHashMap<>();
    private static final Map<LevelStorageSource.LevelStorageAccess, Integer> BORROWED = new IdentityHashMap<>();

    private BackgroundSaveManager() {
    }

    private static Path normalize(Path path) {
        return path.toAbsolutePath().normalize();
    }

    public static void detach(IntegratedServer server) {
        LevelStorageSource.LevelStorageAccess session = ((ServerAccess) server).argon$getStorageSource();
        Path key = normalize(((SessionAccess) session).argon$getPath());
        Entry entry = new Entry(server, session, key);
        BY_SERVER.put(server, entry);
        BY_SESSION.put(session, entry);
        BY_PATH.put(key, entry);
    }

    public static void finished(IntegratedServer server) {
        Entry entry = BY_SERVER.remove(server);
        if (entry == null) {
            return;
        }
        if (entry.deleted) {
            cleanupDeleted(entry.path);
        }
        BY_SESSION.remove(entry.session, entry);
        BY_PATH.remove(entry.path, entry);
    }

    private static void cleanupDeleted(Path worldDir) {
        if (Files.exists(worldDir.resolve("level.dat"))) {
            return;
        }
        try {
            FileUtils.deleteDirectory(worldDir.toFile());
        } catch (IOException | RuntimeException e) {
            ArgonLog.warn("failed cleaning deleted world {}: {}", worldDir, e.getMessage());
        }
    }

    public static boolean isActive() {
        return !BY_SERVER.isEmpty();
    }

    public static Collection<IntegratedServer> activeServers() {
        return List.copyOf(BY_SERVER.keySet());
    }

    public static Optional<IntegratedServer> savingServer(LevelStorageSource.LevelStorageAccess session) {
        Entry entry = BY_SESSION.get(session);
        return entry == null ? Optional.empty() : Optional.of(entry.server);
    }

    public static Optional<IntegratedServer> savingServer(Path path) {
        Entry entry = find(path);
        return entry == null ? Optional.empty() : Optional.of(entry.server);
    }

    public static @Nullable Entry find(Path path) {
        return BY_PATH.isEmpty() ? null : BY_PATH.get(normalize(path));
    }

    public static boolean isDeleted(MinecraftServer server) {
        Entry entry = BY_SERVER.get(server);
        return entry != null && entry.deleted;
    }

    public static boolean isDeleted(LevelStorageSource.LevelStorageAccess session) {
        Entry entry = BY_SESSION.get(session);
        return entry != null && entry.deleted;
    }

    public static void markDeleted(LevelStorageSource.LevelStorageAccess session) {
        Entry entry = BY_SESSION.get(session);
        if (entry != null) {
            entry.deleted = true;
        }
    }

    public static Optional<LevelStorageSource.LevelStorageAccess> borrow(Path path) {
        Entry entry = find(path);
        if (entry == null) {
            return Optional.empty();
        }
        synchronized (entry.session) {
            if (!((SessionAccess) entry.session).argon$isLockValid()) {
                return Optional.empty();
            }
            synchronized (BORROWED) {
                BORROWED.merge(entry.session, 1, Integer::sum);
            }
            return Optional.of(entry.session);
        }
    }

    public static boolean shouldCloseLock(LevelStorageSource.LevelStorageAccess session) {
        synchronized (BORROWED) {
            if (!BORROWED.containsKey(session)) {
                return true;
            }
            BORROWED.computeIfPresent(session, (k, n) -> n > 1 ? n - 1 : null);
            return false;
        }
    }

    public static void await(IntegratedServer server) {
        await(List.of(server), null);
    }

    public static void await(IntegratedServer server, @Nullable CallbackInfo ci) {
        await(List.of(server), ci);
    }

    public static void awaitAll() {
        await(activeServers(), null);
    }

    public static void await(Collection<IntegratedServer> servers, @Nullable CallbackInfo ci) {
        if (servers.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            for (IntegratedServer server : servers) {
                if (Thread.currentThread() == server.getRunningThread()) {
                    throw new IllegalStateException("background save thread cannot wait for itself");
                }
            }
            mc.submit(() -> await(servers, null)).join();
            return;
        }
        for (IntegratedServer server : servers) {
            Thread t = server.getRunningThread();
            if (t != null) {
                t.setPriority(Thread.MAX_PRIORITY);
            }
        }
        Thread.yield();
        String names = String.join(", ", servers.stream().map(s -> s.getWorldData().getLevelName()).toList());
        Component msg = Component.translatable("argon.save.waiting", names);
        Screen prev = mc.gui.screen();
        try {
            mc.gui.setScreen(new SaveWaitScreen(msg, ci));
            while (servers.stream().anyMatch(BackgroundSaveManager::stillSaving) && (ci == null || !ci.isCancelled())) {
                ((ClientAccess) mc).argon$renderFrame(false);
            }
        } finally {
            mc.setScreenAndShow(prev);
        }
    }

    private static boolean stillSaving(IntegratedServer server) {
        if (!BY_SERVER.containsKey(server)) {
            return false;
        }
        Thread t = server.getRunningThread();
        if (t != null && t.isAlive()) {
            return true;
        }
        ArgonLog.warn("background save stopped unexpectedly for {}", server.getWorldData().getLevelName());
        finished(server);
        return false;
    }

    public static void exitAndAwait() {
        stopAll();
        try {
            awaitAll();
        } catch (Throwable err) {
            ArgonLog.error("failed waiting for background saves, joining threads: {}", err.getMessage());
            joinAll();
        }
    }

    public static void shutdown() {
        stopAll();
        joinAll();
    }

    private static void stopAll() {
        for (IntegratedServer server : activeServers()) {
            try {
                ((ServerAccess) server).argon$setRunning(false);
            } catch (Throwable err) {
                ArgonLog.error("failed stopping {}: {}", server.getWorldData().getLevelName(), err.getMessage());
            }
        }
    }

    private static void joinAll() {
        for (IntegratedServer server : activeServers()) {
            Thread t = server.getRunningThread();
            if (t == null) {
                continue;
            }
            try {
                t.join();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
