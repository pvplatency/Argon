package dev.qborder.argon.net;

import java.net.InetSocketAddress;
import java.util.Hashtable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.naming.Context;
import javax.naming.directory.Attribute;
import javax.naming.directory.InitialDirContext;

public final class SrvCache {
    private static final long TTL_MS = 300_000L;
    private static final long NEGATIVE_TTL_MS = 60_000L;
    private static final long FAIL_TTL_MS = 30_000L;
    private static final int DEFAULT_PORT = 25565;

    private static final ConcurrentHashMap<String, Entry> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, CompletableFuture<Endpoint>> IN_FLIGHT = new ConcurrentHashMap<>();
    private static final ExecutorService DNS_POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "argon-srv");
        t.setDaemon(true);
        return t;
    });

    private SrvCache() {
    }

    public record Endpoint(String host, int port) {
    }

    private record Entry(Endpoint endpoint, long expiresAt) {
        boolean fresh(final long now) {
            return now < this.expiresAt;
        }
    }

    public static CompletableFuture<Endpoint> resolveAsync(final String host, final int port) {
        if (port != DEFAULT_PORT || isLiteralIp(host)) {
            return CompletableFuture.completedFuture(new Endpoint(host, port));
        }
        String key = host.toLowerCase();
        long now = System.currentTimeMillis();
        Entry hit = CACHE.get(key);
        if (hit != null && hit.fresh(now)) {
            return CompletableFuture.completedFuture(hit.endpoint());
        }
        return IN_FLIGHT.computeIfAbsent(key, k ->
            CompletableFuture.supplyAsync(() -> lookupSrv(host, port, k), DNS_POOL)
                .whenComplete((ignored, err) -> IN_FLIGHT.remove(k))
        );
    }

    public static void clear() {
        CACHE.clear();
    }

    private static Endpoint lookupSrv(final String host, final int port, final String key) {
        long now = System.currentTimeMillis();
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        env.put("com.sun.jndi.dns.timeout.initial", "1000");
        env.put("com.sun.jndi.dns.timeout.retries", "1");
        InitialDirContext ctx = null;
        try {
            ctx = new InitialDirContext(env);
            Attribute srv = ctx.getAttributes("_minecraft._tcp." + host, new String[]{"SRV"}).get("SRV");
            if (srv == null) {
                Endpoint fallback = new Endpoint(host, port);
                CACHE.put(key, new Entry(fallback, now + NEGATIVE_TTL_MS));
                return fallback;
            }
            String[] parts = srv.get().toString().trim().split("\\s+");
            if (parts.length < 4) {
                Endpoint fallback = new Endpoint(host, port);
                CACHE.put(key, new Entry(fallback, now + NEGATIVE_TTL_MS));
                return fallback;
            }
            String target = parts[3];
            if (target.endsWith(".")) {
                target = target.substring(0, target.length() - 1);
            }
            int targetPort = Integer.parseInt(parts[2]);
            Endpoint resolved = new Endpoint(target, targetPort);
            CACHE.put(key, new Entry(resolved, now + TTL_MS));
            return resolved;
        } catch (Exception e) {
            Endpoint fallback = new Endpoint(host, port);
            CACHE.put(key, new Entry(fallback, now + FAIL_TTL_MS));
            return fallback;
        } finally {
            if (ctx != null) {
                try {
                    ctx.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static boolean isLiteralIp(final String host) {
        if (host.isEmpty()) {
            return false;
        }
        if (host.indexOf(':') >= 0) {
            return true;
        }
        boolean hasDot = false;
        for (int i = 0, n = host.length(); i < n; i++) {
            char c = host.charAt(i);
            if (c == '.') {
                hasDot = true;
            } else if (c < '0' || c > '9') {
                return false;
            }
        }
        return hasDot;
    }

    public static Endpoint parseAddress(final String raw) {
        if (raw == null || raw.isEmpty()) {
            return new Endpoint("", DEFAULT_PORT);
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("[")) {
            int close = trimmed.indexOf(']');
            if (close > 1) {
                String host = trimmed.substring(1, close);
                int port = DEFAULT_PORT;
                if (close + 1 < trimmed.length() && trimmed.charAt(close + 1) == ':') {
                    port = parsePort(trimmed.substring(close + 2));
                }
                return new Endpoint(host, port);
            }
        }
        int firstColon = trimmed.indexOf(':');
        int lastColon = trimmed.lastIndexOf(':');
        if (firstColon > 0 && firstColon == lastColon) {
            String host = trimmed.substring(0, lastColon);
            int port = parsePort(trimmed.substring(lastColon + 1));
            return new Endpoint(host, port);
        }
        return new Endpoint(trimmed, DEFAULT_PORT);
    }

    private static int parsePort(final String str) {
        try {
            int p = Integer.parseInt(str);
            return p >= 1 && p <= 65535 ? p : DEFAULT_PORT;
        } catch (NumberFormatException ignored) {
            return DEFAULT_PORT;
        }
    }

    public static InetSocketAddress unresolved(final Endpoint endpoint) {
        return InetSocketAddress.createUnresolved(endpoint.host(), endpoint.port());
    }
}
