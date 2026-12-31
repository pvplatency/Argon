package dev.qborder.argon.item;

import dev.qborder.argon.cfg.ArgonLog;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.entity.EntityType;

public final class ItemModCompat {
    private static final List<Guard> GUARDS = new ArrayList<>();
    private static boolean guardsInit;
    private static String lastOverride;

    private static boolean sodiumChecked;
    private static MethodHandle sodiumMarkSprite;

    private ItemModCompat() {
    }

    public static boolean isDroppedOverrideActive() {
        if (!guardsInit) {
            guardsInit = true;
            initGuards();
        }
        String active = null;
        for (int i = 0, n = GUARDS.size(); i < n; i++) {
            Guard g = GUARDS.get(i);
            if (g.failed) {
                continue;
            }
            try {
                if (g.check.get()) {
                    active = g.label;
                    break;
                }
            } catch (Throwable t) {
                g.failed = true;
                ArgonLog.warn("item guard {} failed ({})", g.label, t.toString());
            }
        }
        if (!Objects.equals(active, lastOverride)) {
            if (active != null) {
                ArgonLog.info("yielding dropped items while {} is enabled", active);
            } else {
                ArgonLog.info("dropped item batching restored");
            }
            lastOverride = active;
        }
        return active != null;
    }

    public static void markSpritesActive(List<TextureAtlasSprite> sprites) {
        if (!sodiumChecked) {
            sodiumChecked = true;
            try {
                Class<?> api = Class.forName("net.caffeinemc.mods.sodium.client.render.texture.SpriteUtil");
                sodiumMarkSprite = MethodHandles.publicLookup().unreflect(api.getMethod("markSpriteActive", TextureAtlasSprite.class));
            } catch (ReflectiveOperationException ignored) {
                sodiumMarkSprite = null;
            }
        }
        MethodHandle handle = sodiumMarkSprite;
        if (handle == null) {
            return;
        }
        try {
            for (int i = 0, n = sprites.size(); i < n; i++) {
                handle.invoke(sprites.get(i));
            }
        } catch (Throwable t) {
            sodiumMarkSprite = null;
            ArgonLog.warn("sodium sprite mark failed ({})", t.toString());
        }
    }

    private static void initGuards() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded("asa")) {
            addBooleanFieldGuard("asa disableItemEntityMulPose", "io.github.jfglzs.asa.config.Configs$Disables", "DISABLE_ITEM_ENTITY_MULPOSE");
        }
        if (loader.isModLoaded("tweakermore")) {
            addBooleanFieldGuard("tweakermore preciseItemEntityModel", "me.fallenbreath.tweakermore.config.TweakerMoreConfigs", "PRECISE_ITEM_ENTITY_MODEL");
        }
        if (loader.isModLoaded("meteor-client")) {
            addMeteorGuards();
        }
    }

    private static void addBooleanFieldGuard(String label, String owner, String field) {
        try {
            Object opt = Class.forName(owner).getField(field).get(null);
            Method getter = opt.getClass().getMethod("getBooleanValue");
            GUARDS.add(new Guard(label, () -> (boolean) getter.invoke(opt)));
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    private static void addMeteorGuards() {
        try {
            Class<?> modules = Class.forName("meteordevelopment.meteorclient.systems.modules.Modules");
            Method getInst = modules.getMethod("get");
            Method isActive = modules.getMethod("isActive", Class.class);
            Method getMod = modules.getMethod("get", Class.class);

            Class<?> physics = Class.forName("meteordevelopment.meteorclient.systems.modules.render.ItemPhysics");
            GUARDS.add(new Guard("meteor item-physics", () -> {
                Object reg = getInst.invoke(null);
                return reg != null && (boolean) isActive.invoke(reg, physics);
            }));

            Class<?> noRender = Class.forName("meteordevelopment.meteorclient.systems.modules.render.NoRender");
            Method noEntity = noRender.getMethod("noEntity", EntityType.class);
            GUARDS.add(new Guard("meteor no-render items", () -> {
                Object reg = getInst.invoke(null);
                return reg != null && (boolean) isActive.invoke(reg, noRender)
                    && (boolean) noEntity.invoke(getMod.invoke(reg, noRender), net.minecraft.world.entity.EntityTypes.ITEM);
            }));
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    @FunctionalInterface
    private interface Check {
        boolean get() throws Throwable;
    }

    private static final class Guard {
        final String label;
        final Check check;
        boolean failed;

        Guard(String label, Check check) {
            this.label = label;
            this.check = check;
        }
    }
}
