package dev.qborder.argon.mixin.locator;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.qborder.argon.locator.EnderEyeLogic;
import dev.qborder.argon.locator.LocatorConfig;
import net.minecraft.advancements.triggers.UsedEnderEyeTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderEyeItem.class)
public class EnderEyeItemMixin {
    @WrapOperation(
        method = "use",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;findNearestMapStructure(Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;"
        )
    )
    private BlockPos argon$skipSyncLocate(
        ServerLevel level,
        TagKey<Structure> tag,
        BlockPos origin,
        int radius,
        boolean skipKnown,
        Operation<BlockPos> original
    ) {
        if (LocatorConfig.isActive() && LocatorConfig.enderEyes) {
            return BlockPos.ZERO;
        }
        return original.call(level, tag, origin, radius, skipKnown);
    }

    @Inject(
        method = "use",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;setItem(Lnet/minecraft/world/item/ItemStack;)V"
        )
    )
    private void argon$startEyeSearch(
        Level level,
        Player player,
        InteractionHand hand,
        CallbackInfoReturnable<InteractionResult> cir,
        @Local EyeOfEnder eye
    ) {
        if (!LocatorConfig.isActive() || !LocatorConfig.enderEyes) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            EnderEyeLogic.startSearch(serverLevel, player, eye, (EnderEyeItem) (Object) this);
        }
    }

    @WrapWithCondition(
        method = "use",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;signalTo(Lnet/minecraft/world/phys/Vec3;)V"
        )
    )
    private boolean argon$deferSignal(EyeOfEnder eye, Vec3 target) {
        return !LocatorConfig.isActive() || !LocatorConfig.enderEyes;
    }

    @WrapWithCondition(
        method = "use",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/advancements/triggers/UsedEnderEyeTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;)V"
        )
    )
    private boolean argon$deferTrigger(UsedEnderEyeTrigger trigger, ServerPlayer player, BlockPos pos) {
        return !LocatorConfig.isActive() || !LocatorConfig.enderEyes;
    }

    @WrapWithCondition(
        method = "use",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/stats/Stat;)V"
        )
    )
    private boolean argon$deferStat(Player player, Stat<?> stat) {
        return !LocatorConfig.isActive() || !LocatorConfig.enderEyes;
    }
}
