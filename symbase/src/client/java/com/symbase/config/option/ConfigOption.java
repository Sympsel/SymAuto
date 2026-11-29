package com.symbase.config.option;

import lombok.Getter;

@Getter
public abstract class ConfigOption {
    protected final String key;
    protected final String label;
    protected final String desc;

    protected ConfigOption(String key, String label, String desc) {
        this.key = key;
        this.label = label;
        this.desc = desc;
    }

    public abstract String displayValue();

    /**
     * UI/提示要显示默认值时用
     */
    public abstract String displayDefaultValue();

    public abstract void cycle(int direction);

    public abstract String serialize();

    public abstract void deserialize(String value);

    /**
     * 由子类用强类型默认值实现
     */
    public abstract void reset();
}
