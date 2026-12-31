package dev.qborder.argon.mixin.pack;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.pack.PackSelectionState;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PackSelectionModel.class)
public abstract class PackSelectionModelMixin {
    @Shadow
    @Final
    private PackRepository repository;

    @Shadow
    @Final
    private List<Pack> selected;

    @Unique
    private List<String> argon$initialIds;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argon$snapshotInitial(CallbackInfo ci) {
        this.argon$initialIds = this.selected.stream().map(Pack::getId).toList();
    }

    @WrapMethod(method = "commit")
    private void argon$skipUnchangedReload(Operation<Void> original) {
        if (!PackConfig.isKeepSelectedPacksActive() || this.argon$initialIds == null) {
            original.call();
            return;
        }
        boolean prev = PackSelectionState.UNCHANGED.get();
        boolean isLocal = this.repository == Minecraft.getInstance().getResourcePackRepository();
        boolean unchanged = isLocal && this.argon$initialIds.equals(this.selected.stream().map(Pack::getId).toList());
        PackSelectionState.UNCHANGED.set(unchanged);
        try {
            original.call();
        } finally {
            PackSelectionState.UNCHANGED.set(prev);
        }
    }
}
