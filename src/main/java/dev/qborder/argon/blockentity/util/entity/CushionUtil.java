package dev.qborder.argon.blockentity.util.entity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import dev.qborder.argon.blockentity.config.BlockEntityConfig;
import dev.qborder.argon.blockentity.model.BlockEntityStateModel;
import dev.qborder.argon.blockentity.renderer.entity.MeshableEntityTracker.CushionSnapshot;
import dev.qborder.argon.blockentity.resources.ResourceUtil;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
//? if >=26.3 {
import dev.qborder.argon.mixin.blockentity.access.CushionRendererAccessor;
import net.minecraft.client.renderer.entity.CushionRenderer;
//?}
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;

public class CushionUtil{
    private static Map<CacheKey, BlockEntityStateModel> MODEL_CACHE = new ConcurrentHashMap<>();

    public static ModelLayerLocation getModelLayerLocation(){
        //? if >=26.3 {
        return ModelLayers.CUSHION;
        //?} else {
        /*return null;
        *///?}
    }

    public static Identifier getMaterial(DyeColor color){
        //? if >=26.3 {
        return CushionRendererAccessor.argonBe$getTexturesByColor().get(color);
        //?} else {
        /*return null;
        *///?}
    }

    public static BlockEntityStateModel getModel(CushionSnapshot snapshot){

        double relativeX = snapshot.pos().x - snapshot.blockPos().getX();
        double relativeY = snapshot.pos().y - snapshot.blockPos().getY();
        double relativeZ = snapshot.pos().z - snapshot.blockPos().getZ();

        return MODEL_CACHE.computeIfAbsent(new CacheKey(relativeX, relativeY, relativeZ, snapshot.rotation().y, snapshot.color().getId()), (k) -> {
            //? if >=26.3 {
            PoseStack poseStack = new PoseStack();
            poseStack.translate(k.relativeX, k.relativeY, k.relativeZ);
            poseStack.rotate(Axis.YP.rotationDegrees(k.yRot));
            poseStack.rotate(Axis.XP.rotationDegrees(180.0F));
            poseStack.translate(0.0, -0.25, 0.0);
            return new BlockEntityStateModel(getModelLayerLocation(), getMaterial(snapshot.color()), poseStack, BlockEntityConfig.CUSHION_AMBIENT_OCCLUSION.getValue(), null, null);
            //?} else {
            /*return null;
            *///?}
        });
    }

    public static void clearCache(){
        MODEL_CACHE.clear();
    }

    private static record CacheKey(double relativeX, double relativeY, double relativeZ, float yRot, int colorId){}
}