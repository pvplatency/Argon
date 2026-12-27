package dev.qborder.argon.locator;

import dev.qborder.argon.mixin.locator.MerchantOfferAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;

public final class MerchantOfferHelper {
    private MerchantOfferHelper() {
    }

    public static void invalidateOffer(AbstractVillager merchant, MerchantOffer offer) {
        if (LocatorConfig.removeInvalidOffer) {
            merchant.getOffers().remove(offer);
        } else {
            ((MerchantOfferAccessor) offer).argon$setMaxUses(0);
            offer.setToOutOfStock();
        }
    }

    public static void syncOffers(AbstractVillager merchant) {
        if (merchant.getTradingPlayer() instanceof ServerPlayer player && player.containerMenu instanceof MerchantMenu) {
            int level = merchant instanceof Villager villager ? villager.getVillagerData().level() : 1;
            player.sendMerchantOffers(
                player.containerMenu.containerId,
                merchant.getOffers(),
                level,
                merchant.getVillagerXp(),
                merchant.showProgressBar(),
                merchant.canRestock()
            );
        }
    }
}
