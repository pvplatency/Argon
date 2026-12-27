package dev.qborder.argon.blockentity.renderer.entity;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.qborder.argon.blockentity.chunk.ChunkTaskHolder;
import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager;
import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;
import dev.qborder.argon.blockentity.util.entity.CushionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
//? if >=26.3 {
import net.minecraft.world.entity.decoration.Cushion;
//?}
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class MeshableEntityTracker {
    private static final Map<SectionPos, Map<Integer, MeshableEntityData>> meshableEntities = new ConcurrentHashMap<>();

    public static void registerMeshableEntity(Entity entity, BlockPos pos) {
        if(!entity.level().isClientSide() || !((EntityExt)entity).argonBe$isSupported()) return;

        int id = 0;
        try{
            id = entity.getId();
        }
        catch(Exception e){
            return;
        }

        MeshableEntityData data = null;
        SectionPos sectionPos = SectionPos.of(pos);

        //? if >=26.3 {
        if(entity.getType() == EntityTypes.CUSHION && entity instanceof Cushion cushion){
            data = new CushionSnapshot(entity.level(), id, sectionPos, cushion.getPos(), cushion.position(), cushion.getRotationVector(), cushion.getColor());
        }
        //?}

        if(data == null) return;
        getSectionMap(sectionPos).put(id, data);
        ((EntityExt)entity).argonBe$renderModeDelayed(RenderMode.TERRAIN);
        RenderModeManager.setDirty(pos);
    }

    public static void deregisterMeshableEntity(Entity entity, BlockPos pos) {
        if(!entity.level().isClientSide() || !((EntityExt)entity).argonBe$isSupported()) return;

        int id = 0;
        try{
            id = entity.getId();
        }
        catch(Exception e){
            return;
        }

        getSectionMap(pos).remove(id);
        ChunkTaskHolder.addTask(SectionPos.of(pos), () -> ((EntityExt)entity).argonBe$renderMode(RenderMode.ENTITY));
        RenderModeManager.setDirty(pos);
    }

    public static void deleteInvalidMeshableEntity(int id, BlockPos pos) {
        getSectionMap(pos).remove(id);
    }

    public static void updateMeshableEntity(Entity entity, BlockPos pos) {
        if(!entity.level().isClientSide() || !((EntityExt)entity).argonBe$isSupported()) return;
        if(entity.isRemoved()) deregisterMeshableEntity(entity, pos);
        else registerMeshableEntity(entity, pos);
    }

    public static Collection<MeshableEntityData> getMeshableEntities(SectionPos pos) {
        Map<Integer, MeshableEntityData> map = meshableEntities.get(pos);
        if(map == null) return null;
        else return map.values();
    }

    private static Map<Integer, MeshableEntityData> getSectionMap(BlockPos pos){
        return getSectionMap(SectionPos.of(pos));
    }

    private static Map<Integer, MeshableEntityData> getSectionMap(SectionPos pos){
        return meshableEntities.computeIfAbsent(pos, k -> new ConcurrentHashMap<>());
    }

    public static void clearData(){
        meshableEntities.clear();
    }

    public interface MeshableEntityData {
        int id();
        BlockPos blockPos();
        Vec3 pos();
        SectionPos sectionPos();
        Level level();

        public BlockEntityStateModel getModel();

        public boolean isEnabled();
    }

    public record CushionSnapshot(Level level, int id, SectionPos sectionPos, BlockPos blockPos, Vec3 pos, Vec2 rotation, DyeColor color) implements MeshableEntityData {
        public BlockEntityStateModel getModel(){
            return CushionUtil.getModel(this);
        };

        public boolean isEnabled(){
            return BlockEntityConfig.OPTIMISED_CUSHIONS.getValue();
        };
    }
}
