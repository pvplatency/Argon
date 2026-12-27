package dev.qborder.argon.mixin.startup;

import dev.qborder.argon.startup.ResourceLookupCache;
import dev.qborder.argon.startup.StartupConfig;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
//? if >=26.3 {
import net.minecraft.server.packs.FixedPathPackResources;
//?} else {
/*import net.minecraft.server.packs.VanillaPackResources;
*///?}
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if >=26.3 {
@Mixin(FixedPathPackResources.class)
//?} else {
/*@Mixin(VanillaPackResources.class)
*///?}
public abstract class VanillaPackCacheMixin {
    @Unique
    private static final Object ARGON$ABSENT = new Object();

    @Unique
    private volatile Map<Identifier, Object> argon$clientCache;

    @Unique
    private volatile Map<Identifier, Object> argon$serverCache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argon$registerCache(CallbackInfo ci) {
        ResourceLookupCache.registerClearHook(this::argon$clearCache);
    }

    @Unique
    private void argon$clearCache() {
        Map<Identifier, Object> client = this.argon$clientCache;
        if (client != null) {
            client.clear();
        }
        Map<Identifier, Object> server = this.argon$serverCache;
        if (server != null) {
            server.clear();
        }
    }

    @Unique
    private boolean argon$isTargetClass() {
        //? if >=26.3 {
        return (Object) this.getClass() == FixedPathPackResources.class;
        //?} else {
        /*return (Object) this.getClass() == VanillaPackResources.class;
        *///?}
    }

    @Unique
    private Map<Identifier, Object> argon$cacheFor(PackType type) {
        boolean isClient = type == PackType.CLIENT_RESOURCES;
        Map<Identifier, Object> map = isClient ? this.argon$clientCache : this.argon$serverCache;
        if (map == null) {
            synchronized (this) {
                map = isClient ? this.argon$clientCache : this.argon$serverCache;
                if (map == null) {
                    map = new ConcurrentHashMap<>(2048);
                    if (isClient) {
                        this.argon$clientCache = map;
                    } else {
                        this.argon$serverCache = map;
                    }
                }
            }
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void argon$lookupCached(
        PackType packType,
        Identifier location,
        CallbackInfoReturnable<IoSupplier<InputStream>> cir
    ) {
        if (!StartupConfig.isResourceLookupCacheActive() || location == null || !argon$isTargetClass()) {
            return;
        }
        if (packType != PackType.CLIENT_RESOURCES && packType != PackType.SERVER_DATA) {
            return;
        }
        Object cached = argon$cacheFor(packType).get(location);
        if (cached == null) {
            return;
        }
        if (cached == ARGON$ABSENT) {
            cir.setReturnValue(null);
        } else {
            cir.setReturnValue((IoSupplier<InputStream>) cached);
        }
    }

    @Inject(method = "getResource", at = @At("RETURN"))
    private void argon$storeCached(
        PackType packType,
        Identifier location,
        CallbackInfoReturnable<IoSupplier<InputStream>> cir
    ) {
        if (!StartupConfig.isResourceLookupCacheActive() || location == null || !argon$isTargetClass()) {
            return;
        }
        if (packType != PackType.CLIENT_RESOURCES && packType != PackType.SERVER_DATA) {
            return;
        }
        IoSupplier<InputStream> result = cir.getReturnValue();
        argon$cacheFor(packType).put(location, result != null ? result : ARGON$ABSENT);
    }
}
