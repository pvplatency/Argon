package dev.qborder.argon.mixin.advancement;

import dev.qborder.argon.advancement.AdvancementConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.function.Predicate;
//? if <26.3 {
/*import net.minecraft.advancements.predicates.ContextAwarePredicate;
*///?}
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger.SimpleInstance;
//? if >=26.3 {
import net.minecraft.core.Holder;
//?}
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.PlayerAdvancements.TriggerInstanceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootContext;
//? if >=26.3 {
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SimpleCriterionTrigger.class)
public abstract class SimpleCriterionTriggerMixin<T extends SimpleInstance> {
    @Inject(
        method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Predicate;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    @SuppressWarnings("unchecked")
    private void argonAdv$lazyContext(ServerPlayer player, Predicate<T> predicate, CallbackInfo ci) {
        if (!AdvancementConfig.shouldUseLazyContext()) {
            return;
        }
        ci.cancel();
        PlayerAdvancements advancements = player.getAdvancements();
        Map<TriggerInstanceKey, T> listeners = advancements.getTriggerMapForType((SimpleCriterionTrigger<T>) (Object) this);
        if (listeners == null || listeners.isEmpty()) {
            return;
        }

        LootContext context = null;
        List<TriggerInstanceKey> matched = null;

        for (Entry<TriggerInstanceKey, T> entry : listeners.entrySet()) {
            T instance = entry.getValue();
            if (!predicate.test(instance)) {
                continue;
            }
            //? if >=26.3 {
            Optional<Holder<LootItemCondition>> playerPredicate = instance.player();
            if (playerPredicate.isPresent()) {
                if (context == null) {
                    context = EntityPredicate.createContext(player, player);
                }
                if (!playerPredicate.get().value().test(context)) {
                    continue;
                }
            }
            //?} else {
            /*Optional<ContextAwarePredicate> playerPredicate = instance.player();
            if (playerPredicate.isPresent()) {
                if (context == null) {
                    context = EntityPredicate.createContext(player, player);
                }
                if (!playerPredicate.get().matches(context)) {
                    continue;
                }
            }
            *///?}
            if (matched == null) {
                matched = new ArrayList<>();
            }
            matched.add(entry.getKey());
        }

        if (matched != null) {
            for (TriggerInstanceKey key : matched) {
                advancements.award(key.advancement(), key.criterion());
            }
        }
    }
}
