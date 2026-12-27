package dev.qborder.argon.blockentity.renderer.blockentity.ext;

import dev.qborder.argon.blockentity.renderer.entity.ext.EntityExt;

public interface BlockEntityExt extends EntityExt {
    boolean argonBe$renderBoth();
    void argonBe$renderBoth(boolean bl);
    
    byte argonBe$specialKind();
    void argonBe$specialKind(byte b);
}
