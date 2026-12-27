package dev.qborder.argon.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.pack.PackConfig;
import java.util.Collection;
import java.util.function.Consumer;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin {
    @WrapOperation(
        method = "lambda$stitch$2",
        require = 1,
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V"
        )
    )
    private static void argon$parallelMipmaps(
        Collection<TextureAtlasSprite> instance,
        Consumer<? super TextureAtlasSprite> consumer,
        Operation<Void> original
    ) {
        if (!PackConfig.isParallelMipmapsActive()) {
            original.call(instance, consumer);
        } else {
            instance.parallelStream().forEach(consumer);
        }
    }
}
