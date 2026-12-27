package dev.qborder.argon.mixin.locator;

import dev.qborder.argon.ArgonClient;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.locator.MerchantOfferHelper;
import dev.qborder.argon.locator.PendingMaps;
import dev.qborder.argon.locator.StructureLocator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
//? if >=26.3 {
import net.minecraft.core.HolderSet;
//?} else {
/*import net.minecraft.tags.TagKey;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExplorationMapFunction.class)
public abstract class ExplorationMapFunctionMixin {
    //? if >=26.3 {
    @Shadow
    @Final
    private HolderSet<Structure> destination;
    //?} else {
    /*@Shadow
    @Final
    private TagKey<Structure> destination;
    *///?}

    @Shadow
    @Final
    private Holder<MapDecorationType> mapDecoration;

    @Shadow
    @Final
    private byte zoom;

    @Shadow
    @Final
    private int searchRadius;

    @Shadow
    @Final
    private boolean skipKnownStructures;

    @Inject(
        method = "run(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/storage/loot/LootContext;)Lnet/minecraft/world/item/ItemStack;",
        at = @At(
            value = "INVOKE",
            //? if >=26.3 {
            target = "Lnet/minecraft/server/level/ServerLevel;findNearestMapStructure(Lnet/minecraft/core/HolderSet;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;"
            //?} else {
            /*target = "Lnet/minecraft/server/level/ServerLevel;findNearestMapStructure(Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;"
            *///?}
        ),
        cancellable = true
    )
    private void argon$locateMapAsync(ItemStack stack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
        if (!LocatorConfig.isActive() || !LocatorConfig.explorationMaps) {
            return;
        }
        //? if >=26.3 {
        Vec3 rawOrigin = context.getOptional(LootContextParams.ORIGIN);
        //?} else {
        /*Vec3 rawOrigin = context.getOptionalParameter(LootContextParams.ORIGIN);
        *///?}
        if (rawOrigin == null) {
            return;
        }
        ServerLevel level = context.getLevel();
        BlockPos origin = BlockPos.containing(rawOrigin);
        ItemStack pending = PendingMaps.createPending();
        PendingMaps.LootrTarget lootr = PendingMaps.activeLootrTarget();

        StructureLocator.locate(level, destination, origin, searchRadius, skipKnownStructures)
            .handleOnServer((foundPos, error) -> {
                if (error != null) {
                    ArgonClient.LOG.error("[Argon] exploration map locate failed", error);
                    foundPos = null;
                }
                argon$finishMap(level, context, pending, lootr, origin, foundPos);
            });

        cir.setReturnValue(pending);
    }

    @Unique
    private void argon$finishMap(
        ServerLevel level,
        LootContext context,
        ItemStack pending,
        PendingMaps.@Nullable LootrTarget lootr,
        BlockPos origin,
        @Nullable BlockPos foundPos
    ) {
        if (!StructureLocator.isLevelActive(level)) {
            return;
        }
        Component name = PendingMaps.takeName(pending);
        boolean merchantHandled = false;
        //? if >=26.3 {
        Entity entity = context.getOptional(LootContextParams.THIS_ENTITY);
        //?} else {
        /*Entity entity = context.getOptionalParameter(LootContextParams.THIS_ENTITY);
        *///?}
        if (entity instanceof AbstractVillager merchant) {
            if (merchant.isRemoved() || !merchant.isAlive() || merchant.level() != level) {
                return;
            }
            UUID targetId = PendingMaps.trackingId(pending);
            if (targetId != null) {
                for (MerchantOffer offer : merchant.getOffers()) {
                    ItemStack result = offer.getResult();
                    if (targetId.equals(PendingMaps.trackingId(result))) {
                        if (foundPos != null) {
                            PendingMaps.finishMap(result, level, foundPos, zoom, mapDecoration, name);
                        } else {
                            PendingMaps.clearPending(result);
                            MerchantOfferHelper.invalidateOffer(merchant, offer);
                        }
                        merchantHandled = true;
                        break;
                    }
                }
            }
        }

        if (!merchantHandled) {
            if (foundPos != null) {
                boolean updated = PendingMaps.updateInLootr(level, lootr, pending, foundPos, zoom, mapDecoration, name);
                if (!updated) {
                    updated = PendingMaps.updateInContainer(pending, level, foundPos, zoom, mapDecoration, origin, name);
                }
                if (!updated) {
                    PendingMaps.finishMap(pending, level, foundPos, zoom, mapDecoration, name);
                }
            } else {
                boolean cleared = PendingMaps.invalidateInLootr(level, lootr, pending);
                if (!cleared) {
                    cleared = PendingMaps.invalidateInContainer(pending, level, origin);
                }
                if (!cleared) {
                    PendingMaps.clearPending(pending);
                }
            }
        }

        if (entity instanceof AbstractVillager merchant) {
            MerchantOfferHelper.syncOffers(merchant);
        }
    }
}
