package dev.qborder.argon.mixin.startup;

import dev.qborder.argon.startup.ResourceLookupCache;
import dev.qborder.argon.startup.StartupConfig;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PathPackResources.class)
public abstract class PathPackCacheMixin {
    @Unique
    private volatile Map<PackType, Set<String>> argon$namespaces;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argon$registerPathCache(CallbackInfo ci) {
        ResourceLookupCache.registerClearHook(this::argon$clearNamespaces);
    }

    @Unique
    private void argon$clearNamespaces() {
        Map<PackType, Set<String>> map = this.argon$namespaces;
        if (map != null) {
            map.clear();
        }
    }

    @Unique
    private Map<PackType, Set<String>> argon$namespaceMap() {
        Map<PackType, Set<String>> map = this.argon$namespaces;
        if (map == null) {
            synchronized (this) {
                map = this.argon$namespaces;
                if (map == null) {
                    map = new ConcurrentHashMap<>(2);
                    this.argon$namespaces = map;
                }
            }
        }
        return map;
    }

    @Inject(
        method = "getNamespaces(Lnet/minecraft/server/packs/PackType;)Ljava/util/Set;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void argon$cachedNamespaces(PackType type, CallbackInfoReturnable<Set<String>> cir) {
        if (!StartupConfig.isResourceLookupCacheActive() || (Object) this.getClass() != PathPackResources.class) {
            return;
        }
        Set<String> cached = argon$namespaceMap().get(type);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(
        method = "getNamespaces(Lnet/minecraft/server/packs/PackType;)Ljava/util/Set;",
        at = @At("RETURN")
    )
    private void argon$storeNamespaces(PackType type, CallbackInfoReturnable<Set<String>> cir) {
        if (!StartupConfig.isResourceLookupCacheActive() || (Object) this.getClass() != PathPackResources.class) {
            return;
        }
        Set<String> value = cir.getReturnValue();
        if (value != null && !value.isEmpty()) {
            argon$namespaceMap().put(type, value);
        }
    }
}
