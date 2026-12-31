package dev.qborder.argon.startup;

import java.nio.IntBuffer;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.SOFTHRTF;
import org.lwjgl.openal.SOFTOutputLimiter;
import org.lwjgl.openal.SOFTReopenDevice;
import org.lwjgl.system.MemoryStack;

public final class SoundContextReuse {
    public static final ThreadLocal<Boolean> RESOURCE_RELOAD = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private SoundContextReuse() {
    }

    public static boolean reopen(long dev, @Nullable String preferred, @Nullable String fallback, boolean directional) {
        if (dev == 0L
            || ALC.getCapabilities().alcReopenDeviceSOFT == 0L
            || !ALC10.alcIsExtensionPresent(dev, "ALC_SOFT_reopen_device")) {
            return false;
        }
        boolean hrtf = ALC10.alcIsExtensionPresent(dev, "ALC_SOFT_HRTF")
            && ALC10.alcGetInteger(dev, SOFTHRTF.ALC_NUM_HRTF_SPECIFIERS_SOFT) > 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer attrs = stack.mallocInt(7);
            if (hrtf) {
                attrs.put(SOFTHRTF.ALC_HRTF_SOFT).put(directional ? ALC10.ALC_TRUE : ALC10.ALC_FALSE);
                attrs.put(SOFTHRTF.ALC_HRTF_ID_SOFT).put(0);
            }
            attrs.put(SOFTOutputLimiter.ALC_OUTPUT_LIMITER_SOFT).put(ALC10.ALC_TRUE).put(0).flip();
            List<String> candidates = preferred != null
                ? (fallback != null && !Objects.equals(preferred, fallback) ? List.of(preferred, fallback) : List.of(preferred))
                : (fallback != null ? List.of(fallback) : List.of());
            for (String name : candidates) {
                if (SOFTReopenDevice.alcReopenDeviceSOFT(dev, name, attrs)) {
                    return true;
                }
                ALC10.alcGetError(dev);
            }
            if (SOFTReopenDevice.alcReopenDeviceSOFT(dev, (CharSequence) null, attrs)) {
                return true;
            }
            ALC10.alcGetError(dev);
        }
        return false;
    }
}
