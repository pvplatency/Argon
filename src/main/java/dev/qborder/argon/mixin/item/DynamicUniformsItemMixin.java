package dev.qborder.argon.mixin.item;

import dev.qborder.argon.item.ItemPipeline;
//? if =26.2 {
/*import net.minecraft.client.renderer.DynamicUniforms;
*///?} else {
import net.minecraft.client.renderer.DynamicGpuData;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if =26.2 {
/*@Mixin(DynamicUniforms.class)
*///?} else {
@Mixin(DynamicGpuData.class)
//?}
public abstract class DynamicUniformsItemMixin {
    @Inject(method = "reset", at = @At("TAIL"))
    private void argon$rotateItemUniforms(CallbackInfo ci) {
        ItemPipeline.endFrame();
    }
}
