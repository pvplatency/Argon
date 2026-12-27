package dev.qborder.argon.blockentity.compat.vanillin;

import com.zurrtum.create.client.vanillin.VanillaVisuals;
import com.zurrtum.create.client.vanillin.VanillinConfig;
import com.zurrtum.create.client.vanillin.config.Configurator;
import com.zurrtum.create.client.vanillin.config.VisualConfigValue;
import dev.qborder.argon.blockentity.config.BlockEntityOption;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.registry.Registry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.Map;

public class VanillinCompat {
    public static void preventConflicts() {
        Map<BlockEntityType<?>, Configurator.ConfiguredBlockEntity<?>> configurator = VanillaVisuals.CONFIGURATOR.blockEntities;
        boolean supportChest = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.CHEST).getClass() == ModelPart.class;

        for(Map.Entry<BlockEntityType<?>, Configurator.ConfiguredBlockEntity<?>> entry : configurator.entrySet()){
            BlockEntityType<?> type = entry.getKey();

            String group = Registry.getGroup(type);
            if(group == null) continue;
            BlockEntityOption<Boolean> option = BlockEntityConfig.GROUP_TOGGLE_SETTINGS.get(group);
            if(option == null) continue;

            Configurator.ConfiguredBlockEntity<?> configured = configurator.get(type);
            String key = configured.configKey();
            VisualConfigValue value = VanillinConfig.client().blockEntities.get(key).get();
            if (value == VisualConfigValue.DEFAULT) {
                configured.set(
                    !option.getValue() && (supportChest || !group.equals("chest")) ? VisualConfigValue.DEFAULT : VisualConfigValue.DISABLE,
                    VanillinConfig.overrides().blockEntities().get(key)
                );
            }
        }
    }
}
