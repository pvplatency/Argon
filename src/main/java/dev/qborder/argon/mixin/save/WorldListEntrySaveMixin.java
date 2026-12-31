package dev.qborder.argon.mixin.save;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.qborder.argon.save.BackgroundSaveManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldSelectionList.WorldListEntry.class)
public abstract class WorldListEntrySaveMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    LevelSummary summary;

    @WrapOperation(
        method = {"editWorld", "recreateWorld"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/LevelStorageSource;validateAndCreateAccess(Ljava/lang/String;)Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;"
        )
    )
    private LevelStorageSource.LevelStorageAccess argon$borrowSavingOnEdit(
        LevelStorageSource source,
        String levelId,
        Operation<LevelStorageSource.LevelStorageAccess> original
    ) {
        return BackgroundSaveManager.borrow(source.getBaseDir().resolve(levelId))
            .orElseGet(() -> original.call(source, levelId));
    }

    @WrapOperation(
        method = "doDeleteWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/LevelStorageSource;createAccess(Ljava/lang/String;)Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;"
        )
    )
    private LevelStorageSource.LevelStorageAccess argon$borrowSavingOnDelete(
        LevelStorageSource source,
        String levelId,
        Operation<LevelStorageSource.LevelStorageAccess> original
    ) {
        return BackgroundSaveManager.borrow(source.getBaseDir().resolve(levelId))
            .orElseGet(() -> original.call(source, levelId));
    }

    //? if >=26.4 {
    @Inject(method = "extractContent", at = @At("TAIL"))
    private void argon$drawSavingBadge(GuiGraphicsExtractor graphics, boolean hovered, CallbackInfo ci) {
        argon$renderSavingBadge(graphics, graphics.mouseX(), graphics.mouseY());
    }
    //?} else {
    /*@Inject(method = "extractContent", at = @At("TAIL"))
    private void argon$drawSavingBadge(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a, CallbackInfo ci) {
        argon$renderSavingBadge(graphics, mouseX, mouseY);
    }
    *///?}

    private void argon$renderSavingBadge(GuiGraphicsExtractor graphics, int mx, int my) {
        if (!BackgroundSaveManager.isActive()) {
            return;
        }
        BackgroundSaveManager.Entry saving = BackgroundSaveManager.find(
            this.minecraft.getLevelSource().getBaseDir().resolve(this.summary.getLevelId())
        );
        if (saving == null) {
            return;
        }
        WorldSelectionList.WorldListEntry self = (WorldSelectionList.WorldListEntry) (Object) this;
        String label = saving.elapsedLabel() + " \u231B";
        int textW = this.minecraft.font.width(label);
        int textX = self.getContentX() + self.getContentWidth() - textW - 4;
        int textY = self.getContentY() + 1;
        graphics.text(this.minecraft.font, label, textX, textY, 0xFFF59E0B, false);
        if (mx >= textX && mx < textX + textW && my >= textY && my < textY + this.minecraft.font.lineHeight) {
            graphics.setTooltipForNextFrame(
                Component.translatable("menu.savingLevel"),
                mx,
                my
            );
        }
    }
}
