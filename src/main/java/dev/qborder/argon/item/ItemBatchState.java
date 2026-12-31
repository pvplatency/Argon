package dev.qborder.argon.item;

import java.util.List;
import net.minecraft.world.item.ItemStack;

public final class ItemBatchState {
    private ItemBatchState() {
    }

    public interface ComponentStamp {
        int argon$componentStamp();

        void argon$markItemTracked();

        boolean argon$isItemTracked();
    }

    public interface FoilStamp {
        boolean argon$cachedFoil(int tick);
    }

    public interface DropEntityAccess {
        DropCache argon$dropCache();

        boolean argon$dropEligible();

        boolean argon$dropOnFire();

        void argon$invalidateDrop();
    }

    public interface RenderStateTag {
        ItemStack argon$taggedStack();

        void argon$taggedStack(ItemStack stack);

        List<Object> argon$modelTokens();
    }

    public static final class DropCache {
        public ItemStack stack;
        public int stamp;
        public boolean foil;
        public boolean dynamicFoil;
        public ItemMeshBatch batch;
        public int generation = -1;
        public long motionTick = Long.MIN_VALUE;
        public long sceneBuild;
        public long prevBuild;
        public float roll;
        public float rate;
    }
}
