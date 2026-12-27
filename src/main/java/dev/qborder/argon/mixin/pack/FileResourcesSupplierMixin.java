package dev.qborder.argon.mixin.pack;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.qborder.argon.pack.ZipPackTreeBuilder;
import java.util.List;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=26.3 {
import java.util.stream.Stream;
//?}

@Mixin(FilePackResources.FileResourcesSupplier.class)
public abstract class FileResourcesSupplierMixin {
    //? if >=26.3 {
    @ModifyReturnValue(method = "openResources", at = @At("RETURN"))
    private Stream<PackResources> argon$indexOpened(Stream<PackResources> original) {
        List<PackResources> opened = original.toList();
        ZipPackTreeBuilder.indexOpened(opened);
        return opened.stream();
    }
    //?} else {
    /*@ModifyReturnValue(method = "openFull", at = @At("RETURN"))
    private PackResources argon$indexOpened(PackResources original) {
        if (original != null) {
            ZipPackTreeBuilder.indexOpened(List.of(original));
        }
        return original;
    }
    *///?}
}
