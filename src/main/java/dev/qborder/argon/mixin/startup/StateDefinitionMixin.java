package dev.qborder.argon.mixin.startup;

import com.google.common.collect.ImmutableSortedMap;
import dev.qborder.argon.startup.StartupConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StateDefinition.class)
public abstract class StateDefinitionMixin {
    @Unique
    private static final int ARGON$MIN_HASH_PROPERTIES = 5;

    @Shadow
    @Final
    private ImmutableSortedMap<String, Property<?>> propertiesByName;

    @Unique
    private volatile Map<String, Property<?>> argon$propertyIndex;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void argon$indexProperties(
        Function<?, ?> defaultState,
        Object owner,
        StateDefinition.Factory<?, ?> factory,
        Map<String, Property<?>> properties,
        CallbackInfo ci
    ) {
        if (StartupConfig.isFastStateLookupActive() && this.propertiesByName.size() >= ARGON$MIN_HASH_PROPERTIES) {
            this.argon$propertyIndex = new HashMap<>(this.propertiesByName);
        }
    }

    @Inject(method = "getProperty", at = @At("HEAD"), cancellable = true)
    private void argon$fastGetProperty(String name, CallbackInfoReturnable<Property<?>> cir) {
        Map<String, Property<?>> index = this.argon$propertyIndex;
        if (index != null && StartupConfig.isFastStateLookupActive()) {
            cir.setReturnValue(index.get(name));
        }
    }
}
