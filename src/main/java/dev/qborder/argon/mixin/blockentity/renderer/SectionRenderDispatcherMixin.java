package dev.qborder.argon.mixin.blockentity.renderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.qborder.argon.blockentity.chunk.ChunkTaskHolder;

import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.SectionPos;

@Mixin(RenderSection.class)
public abstract class SectionRenderDispatcherMixin {
    @Inject(method = "setSectionMesh", at = @At("RETURN"))
    private void argonBe$onTaskDone(CallbackInfoReturnable<SectionMesh> ci){
        ChunkTaskHolder.executeTasks(SectionPos.of(((RenderSection) (Object) this).getRenderOrigin()));
    }
}
