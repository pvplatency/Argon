package dev.qborder.argon.net;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.multiplayer.ServerData;

public final class ViaBridge {
    private static final MethodHandle TARGET_VERSION = findTargetVersion();
    private static final MethodHandle PROTOCOL = findProtocol();
    private static final MethodHandle SET_TRANSLATING = findTranslatingSetter();

    private ViaBridge() {
    }

    private static MethodHandle findTranslatingSetter() {
        try {
            Class<?> protocolVersion = Class.forName("com.viaversion.viaversion.api.protocol.version.ProtocolVersion");
            return MethodHandles.lookup()
                .findVirtual(ServerData.class, "viaFabricPlus$setTranslatingVersion", MethodType.methodType(void.class, protocolVersion))
                .asType(MethodType.methodType(void.class, ServerData.class, Object.class));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static MethodHandle findTargetVersion() {
        try {
            Class<?> via = Class.forName("com.viaversion.viafabricplus.ViaFabricPlus");
            Class<?> protocolVersion = Class.forName("com.viaversion.viaversion.api.protocol.version.ProtocolVersion");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            MethodHandle impl;
            MethodHandle target;
            try {
                Class<?> api = Class.forName("com.viaversion.viafabricplus.api.ViaFabricPlusAPI");
                impl = lookup.findStatic(via, "api", MethodType.methodType(api));
                target = lookup.findVirtual(api, "targetVersion", MethodType.methodType(protocolVersion));
            } catch (Throwable ignored) {
                Class<?> base = Class.forName("com.viaversion.viafabricplus.api.ViaFabricPlusBase");
                impl = lookup.findStatic(via, "getImpl", MethodType.methodType(base));
                target = lookup.findVirtual(base, "getTargetVersion", MethodType.methodType(protocolVersion));
            }
            return MethodHandles.filterReturnValue(impl, target).asType(MethodType.methodType(Object.class));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static MethodHandle findProtocol() {
        try {
            Class<?> protocolVersion = Class.forName("com.viaversion.viaversion.api.protocol.version.ProtocolVersion");
            return MethodHandles.publicLookup()
                .findVirtual(protocolVersion, "getVersion", MethodType.methodType(int.class))
                .asType(MethodType.methodType(int.class, Object.class));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Object targetVersion() throws Throwable {
        if (TARGET_VERSION == null) {
            throw new IllegalStateException("ViaFabricPlus not loaded");
        }
        return (Object) TARGET_VERSION.invokeExact();
    }

    public static int targetProtocol() throws Throwable {
        Object version = targetVersion();
        if (PROTOCOL == null) {
            throw new IllegalStateException("ViaFabricPlus not loaded");
        }
        return (int) PROTOCOL.invokeExact(version);
    }

    public static void applyTranslatingVersion(final ServerData entry) {
        if (SET_TRANSLATING == null) {
            return;
        }
        try {
            SET_TRANSLATING.invokeExact(entry, targetVersion());
        } catch (Throwable ignored) {
        }
    }
}
