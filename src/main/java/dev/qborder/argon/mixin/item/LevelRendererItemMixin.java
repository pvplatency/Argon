package dev.qborder.argon.mixin.item;

//? if >=26.3 {
import com.mojang.renderpearl.api.commands.RenderPass;
//?}
import dev.qborder.argon.item.DroppedItemBatcher;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererItemMixin {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"
        )
    )
    private void argon$prepareDrops(CallbackInfo ci) {
        DroppedItemBatcher.prepare(this.levelRenderState.cameraRenderState);
    }

    //? if =26.2 {
    /*@Inject(
        method = "lambda$addMainPass$0",
        at = @At(
            value = "INVOKE",
            shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;executeSolid(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V"
        )
    )
    private void argon$flushDrops(CallbackInfo ci) {
        DroppedItemBatcher.flushStandalone();
    }
    *///?} else if =26.3 {
    /*@Inject(method = "executeSolid", at = @At("TAIL"))
    private void argon$flushDrops(
        ChunkSectionsToRender chunks,
        FeatureRenderDispatcher.PreparedFrame frame,
        RenderPass renderPass,
        CallbackInfo ci
    ) {
        DroppedItemBatcher.flush(renderPass);
    }
    *///?} else {
    @Inject(method = "executeSolid", at = @At("TAIL"))
    private void argon$flushDrops(
        ChunkSectionsToRender chunks,
        ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures,
        FeatureRenderDispatcher.PreparedFrame frame,
        RenderPass renderPass,
        boolean hasWaterMask,
        CallbackInfo ci
    ) {
        DroppedItemBatcher.flush(renderPass);
    }
    //?}
}
