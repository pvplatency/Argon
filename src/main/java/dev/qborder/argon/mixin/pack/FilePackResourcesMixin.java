package dev.qborder.argon.mixin.pack;

import com.google.common.collect.Iterators;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.qborder.argon.pack.IndexedZipPack;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.pack.ZipPackCache;
import java.io.InputStream;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FilePackResources.class)
public abstract class FilePackResourcesMixin implements IndexedZipPack {
    @Shadow
    protected abstract String addPrefix(String path);

    @Unique
    private TreeSet<String> argon$fileTree;

    @Unique
    private Map<String, Set<String>> argon$namespaces;

    @Override
    public void argon$setZipIndex(TreeSet<String> fileTree, Map<String, Set<String>> namespaces) {
        this.argon$fileTree = fileTree;
        this.argon$namespaces = namespaces;
    }

    @WrapOperation(
        method = "listResources",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/zip/ZipFile;entries()Ljava/util/Enumeration;"
        )
    )
    private Enumeration<? extends ZipEntry> argon$listIndexed(
        ZipFile instance,
        Operation<Enumeration<? extends ZipEntry>> original,
        @Local(argsOnly = true) PackType packType,
        @Local(ordinal = 0, argsOnly = true) String namespace,
        @Local(ordinal = 1, argsOnly = true) String directory
    ) {
        TreeSet<String> tree = this.argon$fileTree;
        if (tree == null || !PackConfig.isZipIndexActive()) {
            return original.call(instance);
        }
        String root = this.addPrefix(packType.getDirectory() + "/" + namespace + "/");
        String prefix = root + directory + "/";
        return Iterators.asEnumeration(
            Iterators.transform(
                tree.subSet(prefix, prefix + Character.MAX_VALUE).iterator(),
                instance::getEntry
            )
        );
    }

    @WrapMethod(method = "getNamespaces")
    private Set<String> argon$getIndexedNamespaces(PackType packType, Operation<Set<String>> original) {
        Map<String, Set<String>> cached = this.argon$namespaces;
        if (cached == null || !PackConfig.isZipIndexActive()) {
            return original.call(packType);
        }
        return cached.getOrDefault(packType.getDirectory(), Collections.emptySet());
    }

    @WrapOperation(
        method = {"getResource", "listResources"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/IoSupplier;create(Ljava/util/zip/ZipFile;Ljava/util/zip/ZipEntry;)Lnet/minecraft/server/packs/resources/IoSupplier;"
        )
    )
    private IoSupplier<InputStream> argon$cachedZipOpen(
        ZipFile zip,
        ZipEntry entry,
        Operation<IoSupplier<InputStream>> original
    ) {
        if (!PackConfig.isZipIndexActive()) {
            return original.call(zip, entry);
        }
        return () -> ZipPackCache.open(zip, entry);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void argon$clearZipIndex(CallbackInfo ci) {
        this.argon$fileTree = null;
        this.argon$namespaces = null;
    }
}
