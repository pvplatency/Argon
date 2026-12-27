package dev.qborder.argon.blockentity.renderer.blockentity;

import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.renderer.blockentity.ext.BlockEntityExt;
import dev.qborder.argon.blockentity.renderer.blockentity.sign.ext.SignTextExt;
import dev.qborder.argon.mixin.blockentity.access.BaseSpawnerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
//? if >=26.3 {
import net.minecraft.world.level.block.entity.SignTextSlot;
//?}
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class SpecialBlockEntityRenderingManager {
    public static boolean shouldSkipRendering(BlockEntity be) {
        if(!BlockEntityConfig.MOD_TOGGLE.getValue()) return false;
        switch(((BlockEntityExt)be).argonBe$specialKind()){
            case 1 -> { // Sign
                return BlockEntityConfig.OPTIMISED_SIGNS.getValue() && !((BlockEntityExt)be).argonBe$forceEntity() && !((BlockEntityExt)be).argonBe$renderBoth() && ((BlockEntityExt)be).argonBe$isEnabled() && isEmpty((SignBlockEntity)be);
            }
            case 2 -> { // Beacon
                return BlockEntityConfig.OPTIMISED_BEACONS.getValue() && ((BeaconBlockEntity)be).getBeamSections().isEmpty();
            }
            case 3 -> { // Campfire
                return BlockEntityConfig.OPTIMISED_CAMPFIRES.getValue() && isContainerEmpty(((CampfireBlockEntity)be).getItems());
            }
            case 4 -> { // Shelf
                return BlockEntityConfig.OPTIMISED_SHELVES.getValue() && isContainerEmpty(((ShelfBlockEntity)be).getItems());
            }
            case 5 -> { // Spawner
                SpawnerBlockEntity spawnerBe = (SpawnerBlockEntity)be;
                return BlockEntityConfig.OPTIMISED_SPAWNERS.getValue() && ((BaseSpawnerAccessor) spawnerBe.getSpawner()).argonBe$getOrCreateNextSpawnData(spawnerBe.getLevel(), spawnerBe.getLevel().getRandom(), spawnerBe.getBlockPos()).getEntityToSpawn().getString("id").isEmpty();
            }
            case 6 -> { // Vault
                return BlockEntityConfig.OPTIMISED_VAULTS.getValue() && ((VaultBlockEntity)be).getSharedData().getDisplayItem().isEmpty();
            }
            case 7 -> { // Brushable
                BrushableBlockEntity brushableBe = (BrushableBlockEntity)be;
                return BlockEntityConfig.OPTIMISED_BRUSHABLES.getValue() && (brushableBe.getHitDirection() == null || brushableBe.getItem().isEmpty() || brushableBe.getBlockState().getValue(BlockStateProperties.DUSTED) <= 0);
            }
            default -> { 
                return false; 
            }
        }
    }

    private static boolean isContainerEmpty(NonNullList<ItemStack> items) {
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isEmpty(SignBlockEntity be){
        boolean shouldFilter = Minecraft.getInstance().isTextFilteringEnabled();
        //? if >=26.3 {
        return !hasMessage(be.getText(SignTextSlot.FRONT), shouldFilter) && !hasMessage(be.getText(SignTextSlot.BACK), shouldFilter);
        //?} else {
        /*return !hasMessage(be.getText(true), shouldFilter) && !hasMessage(be.getText(false), shouldFilter);
        *///?}
    }

    private static boolean hasMessage(SignText text, boolean filtered){
        return text != null && ((SignTextExt) text).argonBe$hasMessage(filtered);
    }
}
