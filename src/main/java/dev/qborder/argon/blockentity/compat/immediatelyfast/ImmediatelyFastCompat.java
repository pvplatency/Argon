package dev.qborder.argon.blockentity.compat.immediatelyfast;

import net.raphimc.immediatelyfast.ImmediatelyFast;

public class ImmediatelyFastCompat {
    public static boolean isSignTextBufferingEnabled() {
        return ImmediatelyFast.config != null && ImmediatelyFast.config.experimental_sign_text_buffering;
    }
}
