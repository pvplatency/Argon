package dev.qborder.argon.blockentity.config;

public class BlockEntityOption<T> {
    private final String id;
    private T value;
    private final T defaultValue;
    private final Runnable action;

    public BlockEntityOption(String id, T value, T defaultValue, Runnable action) {
        this.id = id;
        this.value = value;
        this.defaultValue = defaultValue;
        this.action = action;
        BlockEntityConfig.ALL_OPTIONS.put(id, this);
    }

    public void resetToDefault() {
        this.value = this.defaultValue;
    }

    public Runnable getRunnable() {
        return this.action;
    }

    public T getValue() {
        return this.value;
    }

    public T getDefaultValue() {
        return this.defaultValue;
    }

    public String getId() {
        return this.id;
    }

    public void setValue(T value) {
        this.value = value;
    }
}
