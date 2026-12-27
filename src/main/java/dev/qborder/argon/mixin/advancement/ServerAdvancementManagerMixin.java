package dev.qborder.argon.mixin.advancement;

import com.google.common.collect.ImmutableMap;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.qborder.argon.advancement.AdvancementFilter;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerAdvancementManager.class)
public abstract class ServerAdvancementManagerMixin {
    //? if >=26.3 {
    @ModifyExpressionValue(
        method = "<init>",
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/ImmutableMap$Builder;buildOrThrow()Lcom/google/common/collect/ImmutableMap;")
    )
    private ImmutableMap<Identifier, AdvancementHolder> argonAdv$filter(ImmutableMap<Identifier, AdvancementHolder> advancements) {
        Map<Identifier, AdvancementHolder> kept = AdvancementFilter.filter(advancements);
        return kept == advancements ? advancements : ImmutableMap.copyOf(kept);
    }
    //?} else {
    /*@ModifyExpressionValue(
        method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
        at = @At(value = "INVOKE", target = "Lcom/google/common/collect/ImmutableMap$Builder;buildOrThrow()Lcom/google/common/collect/ImmutableMap;")
    )
    private ImmutableMap<Identifier, AdvancementHolder> argonAdv$filter(ImmutableMap<Identifier, AdvancementHolder> advancements) {
        Map<Identifier, AdvancementHolder> kept = AdvancementFilter.filter(advancements);
        return kept == advancements ? advancements : ImmutableMap.copyOf(kept);
    }
    *///?}
}
