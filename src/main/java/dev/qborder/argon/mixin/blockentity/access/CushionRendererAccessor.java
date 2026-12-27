//? if >=26.3 {
package dev.qborder.argon.mixin.blockentity.access;

import java.util.EnumMap;
import net.minecraft.client.renderer.entity.CushionRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CushionRenderer.class)
public interface CushionRendererAccessor {
    @Accessor("TEXTURES_BY_COLOR")
    static EnumMap<DyeColor, Identifier> argonBe$getTexturesByColor() {
        throw new AssertionError();
    }
}
//?}
