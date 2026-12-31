package dev.qborder.argon.pack;

public final class PackSelectionState {
    public static final ThreadLocal<Boolean> UNCHANGED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private PackSelectionState() {
    }
}
