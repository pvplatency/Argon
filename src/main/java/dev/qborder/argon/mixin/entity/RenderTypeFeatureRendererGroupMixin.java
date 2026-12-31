package dev.qborder.argon.mixin.entity;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
public abstract class RenderTypeFeatureRendererGroupMixin {
    @Unique
    private static final int MAP_THRESHOLD = 8;

    @Unique
    private Object2IntOpenHashMap<PreparedRenderType> argon$drawIndexMap;

    @Unique
    private int argon$indexedCount;

    @Redirect(
        method = "getOrAddDraw",
        at = @At(value = "INVOKE", target = "Ljava/util/List;indexOf(Ljava/lang/Object;)I")
    )
    private int argon$fastIndexOf(List<PreparedRenderType> list, Object target) {
        int size = list.size();
        if (size <= MAP_THRESHOLD && this.argon$drawIndexMap == null) {
            for (int i = 0; i < size; i++) {
                if (Objects.equals(list.get(i), target)) {
                    return i;
                }
            }
            return -1;
        }
        Object2IntOpenHashMap<PreparedRenderType> map = this.argon$drawIndexMap;
        if (map == null) {
            map = new Object2IntOpenHashMap<>(Math.max(16, size * 2));
            map.defaultReturnValue(-1);
            this.argon$drawIndexMap = map;
            this.argon$indexedCount = 0;
        } else if (size < this.argon$indexedCount) {
            map.clear();
            this.argon$indexedCount = 0;
        }
        for (int i = this.argon$indexedCount; i < size; i++) {
            PreparedRenderType entry = list.get(i);
            if (!map.containsKey(entry)) {
                map.put(entry, i);
            }
        }
        this.argon$indexedCount = size;
        return map.getInt(target);
    }
}
