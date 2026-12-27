package dev.qborder.argon.advancement;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.CriterionTriggerInstance;
//? if <26.3 {
/*import net.minecraft.advancements.predicates.ContextAwarePredicate;
*///?}
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.advancements.triggers.InventoryChangeTrigger.TriggerInstance;
import net.minecraft.advancements.triggers.InventoryChangeTrigger.TriggerInstance.Slots;
import net.minecraft.advancements.triggers.RecipeUnlockedTrigger;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger.SimpleInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.PlayerAdvancements.TriggerInstanceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.storage.loot.LootContext;
//? if >=26.3 {
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
//?}

public final class TriggerDispatch {
    private TriggerDispatch() {
    }

    public static void inventoryChanged(InventoryChangeTrigger trigger, ServerPlayer player, Inventory inventory, ItemStack stack) {
        PlayerAdvancements advancements = player.getAdvancements();
        Map<TriggerInstanceKey, TriggerInstance> listeners = advancements.getTriggerMapForType(trigger);
        if (listeners == null || listeners.isEmpty()) {
            return;
        }
        TriggerIndex<TriggerInstanceKey, Object> index = getOrBuildIndex(advancements, trigger, listeners, TriggerDispatch::inventoryKeys);
        InventoryVisitor visitor = new InventoryVisitor(player, listeners, inventory, stack);
        index.forEachCandidate(stack.getItem(), visitor);
        visitor.awardAll(advancements);
    }

    public static void recipeUnlocked(RecipeUnlockedTrigger trigger, ServerPlayer player, RecipeHolder<?> recipe) {
        PlayerAdvancements advancements = player.getAdvancements();
        Map<TriggerInstanceKey, RecipeUnlockedTrigger.TriggerInstance> listeners = advancements.getTriggerMapForType(trigger);
        if (listeners == null || listeners.isEmpty()) {
            return;
        }
        TriggerIndex<TriggerInstanceKey, Object> index = getOrBuildIndex(advancements, trigger, listeners, TriggerDispatch::recipeKeys);
        Visitor<RecipeUnlockedTrigger.TriggerInstance> visitor = new Visitor<>(player, listeners) {
            @Override
            boolean matches(RecipeUnlockedTrigger.TriggerInstance instance) {
                return instance.matches(recipe);
            }
        };
        index.forEachCandidate(recipe.id(), visitor);
        visitor.awardAll(advancements);
    }

    private static TriggerIndex.Keys<Object> inventoryKeys(TriggerInstance instance) {
        List<ItemPredicate> predicates = instance.items();
        if (predicates.isEmpty()) {
            return TriggerIndex.Keys.generic();
        }
        if (predicates.size() == 1) {
            Set<Object> items = itemsOf(predicates.get(0));
            return items == null ? TriggerIndex.Keys.generic() : TriggerIndex.Keys.of(items);
        }
        if (!slotsAny(instance.slots()) || instance.player().isPresent()) {
            return TriggerIndex.Keys.generic();
        }
        Set<Object> all = new HashSet<>();
        for (ItemPredicate predicate : predicates) {
            Set<Object> items = itemsOf(predicate);
            if (items == null) {
                return TriggerIndex.Keys.generic();
            }
            all.addAll(items);
        }
        return TriggerIndex.Keys.ofCheckOnce(all);
    }

    private static Set<Object> itemsOf(ItemPredicate predicate) {
        Optional<HolderSet<Item>> items = predicate.items();
        if (items.isEmpty()) {
            return null;
        }
        Set<Object> out = new HashSet<>();
        for (Holder<Item> holder : items.get()) {
            out.add(holder.value());
        }
        return out;
    }

    private static boolean slotsAny(Slots slots) {
        return slots.occupied().isAny() && slots.full().isAny() && slots.empty().isAny();
    }

    private static TriggerIndex.Keys<Object> recipeKeys(RecipeUnlockedTrigger.TriggerInstance instance) {
        //? if >=26.3 {
        Set<Object> keys = new HashSet<>();
        for (Holder<Recipe<?>> holder : instance.recipes()) {
            Optional<ResourceKey<Recipe<?>>> key = holder.unwrapKey();
            if (key.isEmpty()) {
                return TriggerIndex.Keys.generic();
            }
            keys.add(key.get());
        }
        return TriggerIndex.Keys.of(keys);
        //?} else {
        /*ResourceKey<Recipe<?>> key = instance.recipe();
        return key == null ? TriggerIndex.Keys.generic() : TriggerIndex.Keys.of(List.of(key));
        *///?}
    }

    @SuppressWarnings("unchecked")
    private static <T extends CriterionTriggerInstance> TriggerIndex<TriggerInstanceKey, Object> getOrBuildIndex(
        PlayerAdvancements advancements,
        CriterionTrigger<T> trigger,
        Map<TriggerInstanceKey, T> listeners,
        Function<T, TriggerIndex.Keys<Object>> classifier
    ) {
        IndexedAdvancements indexed = (IndexedAdvancements) advancements;
        TriggerIndex<TriggerInstanceKey, Object> index = (TriggerIndex<TriggerInstanceKey, Object>) indexed.argonAdv$index(trigger);
        if (index == null || index.size() != listeners.size()) {
            index = new TriggerIndex<>(listener -> {
                Map<TriggerInstanceKey, T> live = advancements.getTriggerMapForType(trigger);
                T instance = live == null ? null : live.get(listener);
                return instance == null ? null : classifier.apply(instance);
            });
            for (TriggerInstanceKey key : listeners.keySet()) {
                index.add(key);
            }
            indexed.argonAdv$putIndex(trigger, index);
        }
        return index;
    }

    private static final class InventoryVisitor extends Visitor<TriggerInstance> {
        private final Inventory inventory;
        private final ItemStack stack;
        private boolean counted;
        private int full;
        private int empty;
        private int occupied;

        InventoryVisitor(ServerPlayer player, Map<TriggerInstanceKey, TriggerInstance> listeners, Inventory inventory, ItemStack stack) {
            super(player, listeners);
            this.inventory = inventory;
            this.stack = stack;
        }

        @Override
        boolean matches(TriggerInstance instance) {
            if (!this.counted && !slotsAny(instance.slots())) {
                this.countSlots();
            }
            return instance.matches(this.inventory, this.stack, this.full, this.empty, this.occupied);
        }

        private void countSlots() {
            this.counted = true;
            for (int i = 0, n = this.inventory.getContainerSize(); i < n; i++) {
                ItemStack slot = this.inventory.getItem(i);
                if (slot.isEmpty()) {
                    this.empty++;
                } else {
                    this.occupied++;
                    if (slot.getCount() >= slot.getMaxStackSize()) {
                        this.full++;
                    }
                }
            }
        }
    }

    private abstract static class Visitor<T extends SimpleInstance> implements Consumer<TriggerInstanceKey> {
        private final ServerPlayer player;
        private final Map<TriggerInstanceKey, T> listeners;
        private LootContext context;
        private List<TriggerInstanceKey> matched;

        Visitor(ServerPlayer player, Map<TriggerInstanceKey, T> listeners) {
            this.player = player;
            this.listeners = listeners;
        }

        abstract boolean matches(T instance);

        @Override
        public final void accept(TriggerInstanceKey key) {
            T instance = this.listeners.get(key);
            if (instance == null || !this.matches(instance)) {
                return;
            }
            //? if >=26.3 {
            Optional<Holder<LootItemCondition>> playerPredicate = instance.player();
            if (playerPredicate.isPresent()) {
                if (this.context == null) {
                    this.context = EntityPredicate.createContext(this.player, this.player);
                }
                if (!playerPredicate.get().value().test(this.context)) {
                    return;
                }
            }
            //?} else {
            /*Optional<ContextAwarePredicate> playerPredicate = instance.player();
            if (playerPredicate.isPresent()) {
                if (this.context == null) {
                    this.context = EntityPredicate.createContext(this.player, this.player);
                }
                if (!playerPredicate.get().matches(this.context)) {
                    return;
                }
            }
            *///?}
            if (this.matched == null) {
                this.matched = new ArrayList<>();
            }
            this.matched.add(key);
        }

        final void awardAll(PlayerAdvancements advancements) {
            if (this.matched != null) {
                for (TriggerInstanceKey key : this.matched) {
                    advancements.award(key.advancement(), key.criterion());
                }
            }
        }
    }
}
