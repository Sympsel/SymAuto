package com.symbase.config.option;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 布尔配置项
 */
public class BooleanOption extends ConfigOption {
    private final boolean defaultValue;
    private final Supplier<Boolean> getter;
    private final Consumer<Boolean> setter;

    public BooleanOption(String key, String label, String desc,
                         Supplier<Boolean> getter, Consumer<Boolean> setter,
                         boolean defaultValue) {
        super(key, label, desc);
        this.defaultValue = defaultValue;
        this.getter = getter;
        this.setter = setter;
    }

    @Override
    public void reset() {
        setter.accept(defaultValue);
    }        // 不再经过字符串解析

    @Override
    public String displayDefaultValue() {
        return defaultValue ? "是" : "否";
    }

    @Override
    public String displayValue() {
        return getter.get() ? "是" : "否";
    }

    @Override
    public void cycle(int direction) {
        setter.accept(!getter.get());
    }

    @Override
    public String serialize() {
        return String.valueOf(getter.get());
    }

    @Override
    public void deserialize(String value) {
        if (value != null) {
            setter.accept(Boolean.parseBoolean(value));
        }
    }
}


