package dev.qborder.argon.locator;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.qborder.argon.ArgonClient;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jspecify.annotations.Nullable;

public final class PendingMaps {
    private static final String WORKING_KEY = "menu.working";
    private static final String PENDING_KEY = "argon.locator.pending";
    private static final String TRACK_ID_KEY = "argon.locator.id";
    private static final String LOOTR_INV_CLASS = "noobanidus.mods.lootr.common.data.LootrInventory";
    private static final String LOOTR_FILLER_CLASS = "noobanidus.mods.lootr.common.api.data.DefaultLootFiller";

    private static final Cache<UUID, Component> NAME_CACHE = CacheBuilder.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(20))
        .maximumSize(3_000)
        .build();
    private static final ConcurrentMap<MethodKey, Method> LOOTR_METHODS = new ConcurrentHashMap<>();
    private static final AtomicBoolean LOOTR_WARNED = new AtomicBoolean();

    private record MethodKey(Class<?> owner, String name) {
    }

    public record LootrTarget(UUID ownerId, @Nullable UUID sourceId, @Nullable String sourceKey, Container container) {
    }

    private PendingMaps() {
    }

    private static void editTag(ItemStack stack, UnaryOperator<CompoundTag> edit) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data != null ? data.copyTag() : new CompoundTag();
        tag = edit.apply(tag);
        if (tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static ItemStack createPending() {
        ItemStack stack = new ItemStack(Items.FILLED_MAP);
        stack.set(DataComponents.ITEM_NAME, Component.translatable(WORKING_KEY));
        UUID id = UUID.randomUUID();
        editTag(stack, tag -> {
            tag.putByte(PENDING_KEY, (byte) 1);
            tag.putString(TRACK_ID_KEY, id.toString());
            return tag;
        });
        return stack;
    }

    public static boolean isPending(ItemStack stack) {
        if (!stack.is(Items.FILLED_MAP)) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return false;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(PENDING_KEY) || tag.contains(TRACK_ID_KEY);
    }

    public static @Nullable UUID trackingId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(TRACK_ID_KEY)) {
            return null;
        }
        String raw = tag.getString(TRACK_ID_KEY).orElse("");
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static void clearPending(ItemStack stack) {
        editTag(stack, tag -> {
            tag.remove(PENDING_KEY);
            tag.remove(TRACK_ID_KEY);
            return tag;
        });
    }

    public static void saveName(ItemStack stack, @Nullable Component name) {
        if (name == null) {
            return;
        }
        UUID id = trackingId(stack);
        if (id != null) {
            NAME_CACHE.put(id, name);
        }
    }

    public static @Nullable Component takeName(ItemStack stack) {
        UUID id = trackingId(stack);
        if (id == null) {
            return null;
        }
        Component name = NAME_CACHE.getIfPresent(id);
        if (name != null) {
            NAME_CACHE.invalidate(id);
        }
        return name;
    }

    public static void finishMap(
        ItemStack stack,
        ServerLevel level,
        BlockPos pos,
        int scale,
        Holder<MapDecorationType> decoration,
        @Nullable Component displayName
    ) {
        MapId existingId = stack.get(DataComponents.MAP_ID);
        MapId mapId = existingId != null ? existingId : level.getFreeMapId();
        MapItemSavedData savedData = MapItemSavedData.createFresh(
            pos.getX(), pos.getZ(), (byte) scale, true, true, level.dimension()
        );
        level.setMapData(mapId, savedData);
        if (existingId == null) {
            stack.set(DataComponents.MAP_ID, mapId);
        }
        MapItem.renderBiomePreviewMap(level, stack);
        MapItemSavedData.addTargetDecoration(stack, pos, "+", decoration);
        if (displayName != null) {
            stack.set(DataComponents.ITEM_NAME, displayName);
        }
        clearPending(stack);
    }

    public static boolean updateInContainer(
        ItemStack pendingStack,
        ServerLevel level,
        BlockPos pos,
        int scale,
        Holder<MapDecorationType> decoration,
        BlockPos containerPos,
        @Nullable Component displayName
    ) {
        return withMatchingSlot(pendingStack, level, containerPos, (container, slot) -> {
            ItemStack actual = container.getItem(slot);
            finishMap(actual, level, pos, scale, decoration, displayName);
            container.setItem(slot, actual);
        });
    }

    public static boolean invalidateInContainer(ItemStack pendingStack, ServerLevel level, BlockPos containerPos) {
        return withMatchingSlot(pendingStack, level, containerPos, (container, slot) ->
            container.setItem(slot, new ItemStack(Items.MAP))
        );
    }

    private static boolean withMatchingSlot(
        ItemStack pendingStack,
        ServerLevel level,
        BlockPos containerPos,
        BiConsumer<Container, Integer> action
    ) {
        BlockEntity be = level.getBlockEntity(containerPos);
        if (!(be instanceof Container container)) {
            return false;
        }
        UUID targetId = trackingId(pendingStack);
        if (targetId == null) {
            return false;
        }
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack slotStack = container.getItem(i);
            if (targetId.equals(trackingId(slotStack))) {
                action.accept(container, i);
                container.setChanged();
                broadcastContainer(level, container);
                return true;
            }
        }
        return false;
    }

    public static void broadcastContainer(ServerLevel level, Container container) {
        for (ServerPlayer player : level.players()) {
            AbstractContainerMenu menu = player.containerMenu;
            if (menu instanceof ChestMenu chestMenu && chestMenu.getContainer() == container) {
                chestMenu.broadcastChanges();
            }
        }
    }

    public static @Nullable LootrTarget activeLootrTarget() {
        if (!FabricLoader.getInstance().isModLoaded("lootr")) {
            return null;
        }
        try {
            Object state = invokeStatic(LOOTR_FILLER_CLASS, "getFillerState");
            if (state == null) {
                return null;
            }
            Object container = invoke(state, "container");
            Object player = invoke(state, "player");
            if (container instanceof Container lootrContainer && isLootrContainer(lootrContainer) && player instanceof Player owner) {
                Object provider = invoke(state, "provider");
                UUID sourceId = readInfoUuid(provider);
                String sourceKey = readInfoKey(provider);
                if (sourceId == null) {
                    sourceId = readInfoUuid(invoke(lootrContainer, "getInfo"));
                }
                if (sourceKey == null) {
                    sourceKey = readInfoKey(invoke(lootrContainer, "getInfo"));
                }
                return new LootrTarget(owner.getUUID(), sourceId, sourceKey, lootrContainer);
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            if (LOOTR_WARNED.compareAndSet(false, true)) {
                ArgonClient.LOG.warn("[Argon] lootr filler state unavailable, falling back", error);
            }
        }
        return null;
    }

    public static boolean updateInLootr(
        ServerLevel level,
        @Nullable LootrTarget target,
        ItemStack pendingStack,
        BlockPos pos,
        int scale,
        Holder<MapDecorationType> decoration,
        @Nullable Component displayName
    ) {
        if (target == null) {
            return false;
        }
        UUID targetId = trackingId(pendingStack);
        if (targetId == null) {
            return false;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(target.ownerId());
        if (player != null && player.containerMenu instanceof ChestMenu chestMenu && sameLootr(chestMenu.getContainer(), target)) {
            for (int i = 0; i < chestMenu.slots.size(); i++) {
                Slot slot = chestMenu.getSlot(i);
                ItemStack slotStack = slot.getItem();
                if (targetId.equals(trackingId(slotStack))) {
                    finishMap(slotStack, level, pos, scale, decoration, displayName);
                    slot.set(slotStack);
                    slot.setChanged();
                    chestMenu.broadcastChanges();
                    return true;
                }
            }
        }
        Container container = target.container();
        if (isLootrContainer(container)) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack slotStack = container.getItem(i);
                if (targetId.equals(trackingId(slotStack))) {
                    finishMap(slotStack, level, pos, scale, decoration, displayName);
                    container.setItem(i, slotStack);
                    container.setChanged();
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean invalidateInLootr(ServerLevel level, @Nullable LootrTarget target, ItemStack pendingStack) {
        if (target == null) {
            return false;
        }
        UUID targetId = trackingId(pendingStack);
        if (targetId == null) {
            return false;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(target.ownerId());
        if (player != null && player.containerMenu instanceof ChestMenu chestMenu && sameLootr(chestMenu.getContainer(), target)) {
            for (int i = 0; i < chestMenu.slots.size(); i++) {
                Slot slot = chestMenu.getSlot(i);
                if (targetId.equals(trackingId(slot.getItem()))) {
                    slot.set(new ItemStack(Items.MAP));
                    slot.setChanged();
                    chestMenu.broadcastChanges();
                    return true;
                }
            }
        }
        Container container = target.container();
        if (isLootrContainer(container)) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                if (targetId.equals(trackingId(container.getItem(i)))) {
                    container.setItem(i, new ItemStack(Items.MAP));
                    container.setChanged();
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isLootrContainer(Container container) {
        return container.getClass().getName().equals(LOOTR_INV_CLASS);
    }

    private static boolean sameLootr(Container container, LootrTarget target) {
        if (!isLootrContainer(container)) {
            return false;
        }
        if (container == target.container()) {
            return true;
        }
        try {
            Object info = invoke(container, "getInfo");
            UUID id = readInfoUuid(info);
            if (id != null && id.equals(target.sourceId())) {
                return true;
            }
            String key = readInfoKey(info);
            return key != null && key.equals(target.sourceKey());
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static @Nullable Object invoke(@Nullable Object target, String method) throws ReflectiveOperationException {
        if (target == null) {
            return null;
        }
        return lookupMethod(target.getClass(), method).invoke(target);
    }

    private static @Nullable Object invokeStatic(String className, String method) throws ReflectiveOperationException {
        return lookupMethod(Class.forName(className), method).invoke(null);
    }

    private static Method lookupMethod(Class<?> owner, String name) throws NoSuchMethodException {
        MethodKey key = new MethodKey(owner, name);
        Method cached = LOOTR_METHODS.get(key);
        if (cached != null) {
            return cached;
        }
        Method resolved = owner.getMethod(name);
        LOOTR_METHODS.putIfAbsent(key, resolved);
        return resolved;
    }

    private static @Nullable UUID readInfoUuid(@Nullable Object info) {
        if (info == null) {
            return null;
        }
        try {
            return invoke(info, "getInfoUUID") instanceof UUID uuid ? uuid : null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static @Nullable String readInfoKey(@Nullable Object info) {
        if (info == null) {
            return null;
        }
        try {
            return invoke(info, "getInfoKey") instanceof String key ? key : null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }
}
