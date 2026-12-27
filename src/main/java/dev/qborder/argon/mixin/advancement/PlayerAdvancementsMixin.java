package dev.qborder.argon.mixin.advancement;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.advancement.IndexedAdvancements;
import dev.qborder.argon.advancement.TriggerIndex;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.PlayerAdvancements.TriggerInstanceKey;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin implements IndexedAdvancements {
    @Unique
    private boolean argonAdv$saved;
    @Unique
    private boolean argonAdv$saveFailed;
    @Unique
    private Map<CriterionTrigger<?>, TriggerIndex<TriggerInstanceKey, ?>> argonAdv$indexes;

    @Override
    public TriggerIndex<?, ?> argonAdv$index(CriterionTrigger<?> trigger) {
        return this.argonAdv$indexes == null ? null : this.argonAdv$indexes.get(trigger);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void argonAdv$putIndex(CriterionTrigger<?> trigger, TriggerIndex<?, ?> index) {
        if (this.argonAdv$indexes == null) {
            this.argonAdv$indexes = new IdentityHashMap<>();
        }
        this.argonAdv$indexes.put(trigger, (TriggerIndex<TriggerInstanceKey, ?>) index);
    }

    @Inject(
        method = "addListener(Lnet/minecraft/advancements/triggers/Criterion;Lnet/minecraft/server/PlayerAdvancements$TriggerInstanceKey;)V",
        at = @At("RETURN")
    )
    private void argonAdv$onAddListener(Criterion<?> criterion, TriggerInstanceKey key, CallbackInfo ci) {
        if (this.argonAdv$indexes != null) {
            TriggerIndex<TriggerInstanceKey, ?> index = this.argonAdv$indexes.get(criterion.trigger());
            if (index != null) {
                index.add(key);
            }
        }
    }

    @Inject(
        method = "removeListener(Lnet/minecraft/advancements/triggers/CriterionTrigger;Lnet/minecraft/server/PlayerAdvancements$TriggerInstanceKey;)V",
        at = @At("RETURN")
    )
    private void argonAdv$onRemoveListener(CriterionTrigger<?> trigger, TriggerInstanceKey key, CallbackInfo ci) {
        if (this.argonAdv$indexes != null) {
            TriggerIndex<TriggerInstanceKey, ?> index = this.argonAdv$indexes.get(trigger);
            if (index != null) {
                index.remove(key);
            }
        }
    }

    @Inject(method = "clearTriggers", at = @At("RETURN"))
    private void argonAdv$onClearTriggers(CallbackInfo ci) {
        this.argonAdv$indexes = null;
    }

    @Inject(method = "award", at = @At("RETURN"))
    private void argonAdv$onAward(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            this.argonAdv$saved = false;
        }
    }

    @Inject(method = "revoke", at = @At("RETURN"))
    private void argonAdv$onRevoke(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            this.argonAdv$saved = false;
        }
    }

    @Inject(method = "reload", at = @At("RETURN"))
    private void argonAdv$onReload(ServerAdvancementManager manager, CallbackInfo ci) {
        this.argonAdv$saved = false;
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void argonAdv$skipUnchanged(CallbackInfo ci) {
        if (this.argonAdv$saved && AdvancementConfig.shouldSkipUnchangedSaves()) {
            ci.cancel();
            return;
        }
        this.argonAdv$saveFailed = false;
    }

    @Inject(
        method = "save",
        at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V"),
        require = 0
    )
    private void argonAdv$onSaveError(CallbackInfo ci) {
        this.argonAdv$saveFailed = true;
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void argonAdv$onSaved(CallbackInfo ci) {
        if (!this.argonAdv$saveFailed) {
            this.argonAdv$saved = true;
        }
    }
}
