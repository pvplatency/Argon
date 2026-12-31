package dev.qborder.argon.locator;

import com.google.common.base.Stopwatch;
import dev.qborder.argon.cfg.ArgonLog;
import dev.qborder.argon.mixin.locator.LocateCommandAccessor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
//? if <26.4 {
/*import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;

public final class LocateCommandHelper {
    private static final int BIOME_STEP_HORIZONTAL = 32;
    private static final int BIOME_STEP_VERTICAL = 64;

    private LocateCommandHelper() {
    }

    //? if >=26.4 {
    public static void locateStructure(
        CommandSourceStack source,
        ResourceOrTagArgument.Result<Structure> target,
        HolderSet<Structure> holders
    ) {
    //?} else {
    /*public static void locateStructure(
        CommandSourceStack source,
        ResourceOrTagKeyArgument.Result<Structure> target,
        HolderSet<Structure> holders
    ) {
    *///?}
        BlockPos origin = BlockPos.containing(source.getPosition());
        Stopwatch timer = Stopwatch.createStarted(Util.TICKER);
        StructureLocator.locatePair(source.getLevel(), holders, origin, 100, false)
            .handleOnServer((found, error) -> {
                if (!StructureLocator.isLevelActive(source.getLevel())) {
                    return;
                }
                timer.stop();
                if (error != null) {
                    ArgonLog.error("[Argon] /locate structure failed for {}", target.asPrintable(), error);
                    source.sendFailure(Component.translatable("argon.locator.failed", target.asPrintable()));
                } else if (found != null) {
                    LocateCommand.showLocateResult(
                        source, target, origin, found, "commands.locate.structure.success", false, timer.elapsed()
                    );
                } else {
                    source.sendFailure(ComponentUtils.fromMessage(
                        LocateCommandAccessor.argon$structureNotFound().create(target.asPrintable()).getRawMessage()
                    ));
                }
            });
    }

    public static void locateBiome(CommandSourceStack source, ResourceOrTagArgument.Result<Biome> biome) {
        BlockPos origin = BlockPos.containing(source.getPosition());
        Stopwatch timer = Stopwatch.createStarted(Util.TICKER);
        int radius = LocatorConfig.biomeSearchRadius;
        StructureLocator.locateBiome(
            source.getLevel(), biome, origin, radius, BIOME_STEP_HORIZONTAL, BIOME_STEP_VERTICAL
        ).handleOnServer((found, error) -> {
            if (!StructureLocator.isLevelActive(source.getLevel())) {
                return;
            }
            timer.stop();
            if (error != null) {
                ArgonLog.error("[Argon] /locate biome failed for {}", biome.asPrintable(), error);
                source.sendFailure(Component.translatable("argon.locator.failed", biome.asPrintable()));
            } else if (found != null) {
                LocateCommand.showLocateResult(
                    source, biome, origin, found, "commands.locate.biome.success", true, timer.elapsed()
                );
            } else {
                source.sendFailure(ComponentUtils.fromMessage(
                    LocateCommandAccessor.argon$biomeNotFound().create(biome.asPrintable()).getRawMessage()
                ));
            }
        });
    }
}
