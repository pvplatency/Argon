package dev.qborder.argon.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.pack.PackSelectionState;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Options.class)
public abstract class OptionsPackMixin {
    @Shadow
    public List<String> resourcePacks;

    @Shadow
    public List<String> incompatibleResourcePacks;

    @Inject(method = "updateResourcePacks", at = @At("HEAD"))
    private void argon$keepSelectedPacks(PackRepository repo, CallbackInfo ci) {
        if (!PackConfig.isKeepSelectedPacksActive() || !this.resourcePacks.isEmpty()) {
            return;
        }
        for (Pack pack : ((PackRepositoryInvoker) repo).argon$rebuildSelected(List.of())) {
            if (!pack.isFixedPosition()) {
                this.resourcePacks.add(pack.getId());
                if (!pack.getCompatibility().isCompatible()) {
                    this.incompatibleResourcePacks.add(pack.getId());
                }
            }
        }
    }

    @WrapOperation(
        method = "updateResourcePacks",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;"
        )
    )
    private CompletableFuture<Void> argon$skipUnchangedPackReload(Minecraft mc, Operation<CompletableFuture<Void>> original) {
        if (PackConfig.isKeepSelectedPacksActive() && PackSelectionState.UNCHANGED.get()) {
            return CompletableFuture.completedFuture(null);
        }
        return original.call(mc);
    }
}
