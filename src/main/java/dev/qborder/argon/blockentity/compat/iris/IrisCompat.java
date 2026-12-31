package dev.qborder.argon.blockentity.compat.iris;

import net.irisshaders.iris.api.v0.IrisApi;

public class IrisCompat {
    public static boolean isShadowPass(){
        return IrisApi.getInstance().isRenderingShadowPass();
    }

    public static boolean isShaderPackInUse(){
        return IrisApi.getInstance().isShaderPackInUse();
    }
}
