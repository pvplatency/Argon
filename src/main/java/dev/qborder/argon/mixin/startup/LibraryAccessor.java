package dev.qborder.argon.mixin.startup;

import com.mojang.blaze3d.audio.Library;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Library.class)
public interface LibraryAccessor {
    @Accessor("currentDevice")
    long argon$getCurrentDevice();

    @Accessor("currentDeviceName")
    String argon$getCurrentDeviceName();
}
