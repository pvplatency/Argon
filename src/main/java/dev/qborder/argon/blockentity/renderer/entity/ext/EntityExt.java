package dev.qborder.argon.blockentity.renderer.entity.ext;

import dev.qborder.argon.blockentity.renderer.misc.RenderModeManager.RenderMode;

public interface EntityExt {
    boolean argonBe$isSupported();
    void argonBe$isSupported(boolean bl);

    RenderMode argonBe$renderMode();
    void argonBe$renderMode(RenderMode mode);

    RenderMode argonBe$renderModeDelayed();
    void argonBe$renderModeDelayed(RenderMode mode);

    boolean argonBe$hasSpecialRenderer();
    void argonBe$hasSpecialRenderer(boolean bl);

    boolean argonBe$isTimerFinished();
    void argonBe$setTimer(long start, int duration);

    boolean argonBe$isEnabled();
    void argonBe$isEnabled(boolean bl);

    boolean argonBe$forceEntity();
    void argonBe$forceEntity(boolean bl);
}
