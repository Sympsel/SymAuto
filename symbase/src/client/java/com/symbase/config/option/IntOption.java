package com.symbase.config.option;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class IntOption extends ConfigOption {
    private final IntSupplier getter;
    private final IntConsumer setter;
    private final int min;
    private final int max;
    private final int step;
    private final int defaultValue;


    public IntOption(String key, String label, String desc,
                     IntSupplier getter, IntConsumer setter,
                     int min, int max, int step, int defaultValue) {
        super(key, label, desc);
        this.getter = getter;
        this.setter = setter;
        this.min = min;
        this.max = max;
        this.step = Math.max(1, step);
        this.defaultValue = defaultValue;
    }

    public IntOption(String key, String label, String desc,
                     IntSupplier getter, IntConsumer setter,
                     int min, int max, int step) {
        super(key, label, desc);
        this.getter = getter;
        this.setter = setter;
        this.min = min;
        this.max = max;
        this.step = Math.max(1, step);
        this.defaultValue = getter.getAsInt();
    }

    @Override
    public String displayValue() {
        return String.valueOf(getter.getAsInt());
    }

    @Override
    public void cycle(int direction) {
        int v = getter.getAsInt() + direction * step;
        setter.accept(Math.clamp(v, min, max));
    }

    @Override
    public String serialize() {
        return String.valueOf(getter.getAsInt());
    }

    @Override
    public void deserialize(String value) {
        try {
            setter.accept(Math.clamp(Integer.parseInt(value), min, max));
        } catch (NumberFormatException ignored) {
        }
    }

    @Override
    public void reset() {
        setter.accept(defaultValue);
    }

    @Override
    public String displayDefaultValue() {
        return String.valueOf(defaultValue);
    }
}


