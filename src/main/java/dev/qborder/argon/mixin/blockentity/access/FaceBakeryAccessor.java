package dev.qborder.argon.mixin.blockentity.access;

import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FaceBakery.class)
public interface FaceBakeryAccessor {
    @Invoker("recalculateWinding")
    static void argonBe$recalculateWinding(Vector3fc[] positions, long[] uvs, Direction direction) {
        throw new AssertionError();
    }
}
