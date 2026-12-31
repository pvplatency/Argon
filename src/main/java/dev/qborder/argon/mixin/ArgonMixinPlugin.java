package dev.qborder.argon.mixin;

import dev.qborder.argon.advancement.AdvancementConfig;
import dev.qborder.argon.cfg.ArgonBootstrap;
import dev.qborder.argon.chunks.ChunkLoadConfig;
import dev.qborder.argon.cfg.Feature;
import dev.qborder.argon.cfg.FeatureRegistry;
import dev.qborder.argon.cull.EntityCullConfig;
import dev.qborder.argon.cull.LeafCullConfig;
import dev.qborder.argon.locator.LocatorConfig;
import dev.qborder.argon.pack.PackConfig;
import dev.qborder.argon.save.BackgroundSaveConfig;
import dev.qborder.argon.startup.StartupConfig;
import dev.qborder.argon.text.TextConfig;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ArgonMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(final String mixinPackage) {
        ArgonBootstrap.init();
        AdvancementConfig.load();
        ChunkLoadConfig.load();
        EntityCullConfig.load();
        LeafCullConfig.load();
        LocatorConfig.load();
        PackConfig.load();
        BackgroundSaveConfig.load();
        StartupConfig.load();
        TextConfig.load();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
        int dot = mixinClassName.lastIndexOf('.');
        String shortName = dot >= 0 ? mixinClassName.substring(dot + 1) : mixinClassName;
        FabricLoader loader = FabricLoader.getInstance();
        if (mixinClassName.contains(".advancement.") && loader.isModLoaded("achiopt")) {
            return false;
        }
        if (mixinClassName.contains(".chunks.engine.") && (!ChunkLoadConfig.enabled || loader.isModLoaded("c2me"))) {
            return false;
        }
        if (mixinClassName.contains(".chunks.lighting.") && (loader.isModLoaded("scalablelux") || loader.isModLoaded("starlight") || loader.isModLoaded("c2me"))) {
            return false;
        }
        if (mixinClassName.contains(".cull.EntityRenderDispatcherCullMixin") && loader.isModLoaded("entityculling")) {
            return false;
        }
        if (mixinClassName.contains(".pregen.") && loader.isModLoaded("moonrise")) {
            return false;
        }
        if (shortName.startsWith("Sodium") && !loader.isModLoaded("sodium")) {
            return false;
        }
        if (mixinClassName.contains(".compat.sodium.") && !loader.isModLoaded("sodium") && !loader.isModLoaded("embeddium")) {
            return false;
        }
        if (mixinClassName.contains(".compat.vulkanmod.") && !loader.isModLoaded("vulkanmod")) {
            return false;
        }
        if (mixinClassName.contains(".compat.vanillin.") && !loader.isModLoaded("vanillin") && !loader.isModLoaded("create") && !loader.isModLoaded("create-fly")) {
            return false;
        }
        if (mixinClassName.contains(".compat.lootr.") && !loader.isModLoaded("lootr")) {
            return false;
        }
        if (mixinClassName.contains(".compat.netherchested.") && !loader.isModLoaded("netherchested")) {
            return false;
        }
        List<Feature> owners = FeatureRegistry.ownersOfMixin(shortName);
        if (owners.isEmpty()) {
            return true;
        }
        for (int i = 0, n = owners.size(); i < n; i++) {
            if (owners.get(i).isEnabled()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
    }
}
