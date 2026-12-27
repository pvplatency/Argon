package dev.qborder.argon.locator;

import dev.qborder.argon.ArgonClient;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class EnderEyeLogic {
    private static final long TIMEOUT_SECONDS = 60L;

    private EnderEyeLogic() {
    }

    public static void startSearch(ServerLevel level, Player player, EyeOfEnder eye, EnderEyeItem item) {
        ((EnderEyeTarget) eye).argon$setLocating(true);
        StructureLocator.SearchHandle<BlockPos> handle = StructureLocator.locate(
            level, StructureTags.EYE_OF_ENDER_LOCATED, player.blockPosition(), 100, false
        ).withTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        handle.handleOnServer((pos, error) -> onResult(level, player, eye, item, handle, pos, error));
    }

    private static void onResult(
        ServerLevel level,
        Player player,
        EyeOfEnder eye,
        EnderEyeItem item,
        StructureLocator.SearchHandle<BlockPos> handle,
        @Nullable BlockPos pos,
        @Nullable Throwable error
    ) {
        if (!StructureLocator.isLevelActive(level)) {
            return;
        }
        ((EnderEyeTarget) eye).argon$setLocating(false);
        if (!eye.isAlive() || eye.isRemoved()) {
            return;
        }
        if (error instanceof TimeoutException) {
            ArgonClient.LOG.warn("[Argon] ender eye locate timed out after {}s", TIMEOUT_SECONDS);
            handle.cancel();
            refund(level, player, eye);
            return;
        }
        if (error != null) {
            ArgonClient.LOG.error("[Argon] ender eye locate failed", error);
            refund(level, player, eye);
            return;
        }
        if (pos == null) {
            refund(level, player, eye);
            return;
        }
        eye.signalTo(Vec3.atLowerCornerOf(pos));
        if (!player.isRemoved() && player.level() == eye.level()) {
            if (player instanceof ServerPlayer serverPlayer) {
                CriteriaTriggers.USED_ENDER_EYE.trigger(serverPlayer, pos);
            }
            player.awardStat(Stats.ITEM_USED.get(item));
        }
    }

    private static void refund(ServerLevel level, Player player, EyeOfEnder eye) {
        if (!player.hasInfiniteMaterials()) {
            level.addFreshEntity(new ItemEntity(level, eye.getX(), eye.getY(), eye.getZ(), new ItemStack(Items.ENDER_EYE)));
        }
        eye.discard();
    }
}
