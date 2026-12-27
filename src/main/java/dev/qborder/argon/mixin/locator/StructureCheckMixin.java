package dev.qborder.argon.mixin.locator;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(StructureCheck.class)
public abstract class StructureCheckMixin {
    @WrapMethod(method = "checkStart")
    private StructureCheckResult argon$lockCheckStart(
        ChunkPos pos,
        Structure structure,
        StructurePlacement placement,
        boolean requireUnreferenced,
        Operation<StructureCheckResult> original
    ) {
        synchronized (this) {
            return original.call(pos, structure, placement, requireUnreferenced);
        }
    }

    @WrapMethod(method = "onStructureLoad")
    private void argon$lockStructureLoad(
        ChunkPos pos,
        Map<Structure, StructureStart> starts,
        Operation<Void> original
    ) {
        synchronized (this) {
            original.call(pos, starts);
        }
    }

    @WrapMethod(method = "incrementReference")
    private void argon$lockIncrementReference(
        ChunkPos pos,
        Structure structure,
        Operation<Void> original
    ) {
        synchronized (this) {
            original.call(pos, structure);
        }
    }
}
