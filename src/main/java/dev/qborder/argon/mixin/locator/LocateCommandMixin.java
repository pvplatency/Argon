package dev.qborder.argon.mixin.locator;

import com.llamalad7.mixinextras.sugar.Local;
import dev.qborder.argon.locator.LocateCommandHelper;
import dev.qborder.argon.locator.LocatorConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
//? if <26.4 {
/*import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
*///?}
import net.minecraft.core.HolderSet;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocateCommand.class)
public class LocateCommandMixin {
    @Inject(
        method = "locateStructure",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;findNearestMapStructure(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/HolderSet;Lnet/minecraft/core/BlockPos;IZ)Lcom/mojang/datafixers/util/Pair;"
        ),
        cancellable = true
    )
    //? if >=26.4 {
    private static void argon$locateStructureAsync(
        CommandSourceStack source,
        ResourceOrTagArgument.Result<Structure> target,
        CallbackInfoReturnable<Integer> cir,
        @Local HolderSet<Structure> holders
    ) {
    //?} else {
    /*private static void argon$locateStructureAsync(
        CommandSourceStack source,
        ResourceOrTagKeyArgument.Result<Structure> target,
        CallbackInfoReturnable<Integer> cir,
        @Local HolderSet<Structure> holders
    ) {
    *///?}
        if (!LocatorConfig.isActive() || !LocatorConfig.locateCommand) {
            return;
        }
        LocateCommandHelper.locateStructure(source, target, holders);
        cir.setReturnValue(1);
    }

    @Inject(
        method = "locateBiome",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;findClosestBiome3d(Ljava/util/function/Predicate;Lnet/minecraft/core/BlockPos;III)Lcom/mojang/datafixers/util/Pair;"
        ),
        cancellable = true
    )
    private static void argon$locateBiomeAsync(
        CommandSourceStack source,
        ResourceOrTagArgument.Result<Biome> biome,
        CallbackInfoReturnable<Integer> cir
    ) {
        if (!LocatorConfig.isActive() || !LocatorConfig.locateBiomeCommand) {
            return;
        }
        LocateCommandHelper.locateBiome(source, biome);
        cir.setReturnValue(1);
    }
}
