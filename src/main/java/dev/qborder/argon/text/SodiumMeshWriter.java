package dev.qborder.argon.text;

import com.mojang.blaze3d.vertex.VertexConsumer;
//? if =26.3 {
/*import com.mojang.renderpearl.api.vertex.VertexFormat;
*///?} else {
import com.mojang.blaze3d.vertex.VertexFormat;
//?}
import dev.qborder.argon.ArgonClient;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

final class SodiumMeshWriter {
    private static final boolean SODIUM_LOADED = FabricLoader.getInstance().isModLoaded("sodium");

    private SodiumMeshWriter() {
    }

    static boolean isAvailable() {
        return SODIUM_LOADED && Bridge.AVAILABLE;
    }

    static boolean canWrite(VertexConsumer out) {
        return SODIUM_LOADED && Bridge.canWrite(out);
    }

    static void write(VertexConsumer out, ByteBuffer mesh, int vertexCount, VertexFormat format, MemoryStack stack) {
        Bridge.write(out, mesh, vertexCount, format, stack);
    }

    private static final class Bridge {
        private static final @Nullable MethodHandle CAN_USE_INTRINSICS = findMethod("canUseIntrinsics", MethodType.methodType(boolean.class));
        private static final @Nullable MethodHandle PUSH = findMethod("push", MethodType.methodType(void.class, MemoryStack.class, long.class, int.class, VertexFormat.class));
        static final boolean AVAILABLE = CAN_USE_INTRINSICS != null && PUSH != null;

        private static @Nullable MethodHandle findMethod(String name, MethodType type) {
            for (String candidate : new String[]{"sodium$" + name, name}) {
                try {
                    return MethodHandles.lookup().findVirtual(VertexBufferWriter.class, candidate, type);
                } catch (ReflectiveOperationException ignored) {
                }
            }
            ArgonClient.LOG.warn("[Argon] Sodium VertexBufferWriter.{} missing, cached text meshes off", name);
            return null;
        }

        static boolean canWrite(VertexConsumer out) {
            if (!AVAILABLE || !(out instanceof VertexBufferWriter writer)) {
                return false;
            }
            try {
                return (boolean) CAN_USE_INTRINSICS.invokeExact(writer);
            } catch (Throwable e) {
                throw new IllegalStateException("[Argon] Sodium vertex writer check failed", e);
            }
        }

        static void write(VertexConsumer out, ByteBuffer mesh, int vertexCount, VertexFormat format, MemoryStack stack) {
            VertexBufferWriter writer = (VertexBufferWriter) out;
            try (MemoryStack frame = stack.push()) {
                PUSH.invokeExact(writer, frame, MemoryUtil.memAddress(mesh), vertexCount, format);
            } catch (Throwable e) {
                throw new IllegalStateException("[Argon] Sodium vertex writer push failed", e);
            }
        }
    }
}
