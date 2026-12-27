package dev.qborder.argon.net;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.util.Util;

public final class ServerIconSaver {
    public static final Object FILE_LOCK = new Object();
    private static final long SAVE_DELAY_MS = 2_000L;
    private static final Map<String, byte[]> PENDING = new HashMap<>();

    private ServerIconSaver() {
    }

    public static void apply(final ServerData entry, final ServerStatus.Favicon favicon, final Runnable saver) {
        if (favicon == null) {
            return;
        }
        byte[] iconBytes = favicon.iconBytes();
        if (Arrays.equals(iconBytes, entry.getIconBytes())) {
            return;
        }
        entry.setIconBytes(ServerData.validateIcon(iconBytes));
        saver.run();
    }

    public static void queueSave(final ServerData entry) {
        synchronized (PENDING) {
            boolean schedule = PENDING.isEmpty();
            PENDING.put(entry.ip, entry.getIconBytes());
            if (schedule) {
                CompletableFuture.delayedExecutor(SAVE_DELAY_MS, TimeUnit.MILLISECONDS, Minecraft.getInstance())
                    .execute(ServerIconSaver::flushPending);
            }
        }
    }

    private static void flushPending() {
        Map<String, byte[]> snapshot;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) {
                return;
            }
            snapshot = new HashMap<>(PENDING);
            PENDING.clear();
        }
        Util.ioPool().execute(() -> writeIcons(snapshot));
    }

    private static void writeIcons(final Map<String, byte[]> icons) {
        synchronized (FILE_LOCK) {
            ServerList list = new ServerList(Minecraft.getInstance());
            list.load();
            boolean changed = false;
            for (int i = 0, n = list.size(); i < n; i++) {
                ServerData data = list.get(i);
                if (!icons.containsKey(data.ip)) {
                    continue;
                }
                byte[] next = icons.get(data.ip);
                if (Arrays.equals(next, data.getIconBytes())) {
                    continue;
                }
                data.setIconBytes(next);
                changed = true;
            }
            if (changed) {
                list.save();
            }
        }
    }
}
