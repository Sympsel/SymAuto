package com.symbase.config.option;

import com.symbase.annotation.BooleanConfigurationItem;
import com.symbase.annotation.IntConfigurationItem;
import com.symbase.function.base.SymAbstractFunction;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

/**
 * 把 {@link BooleanConfigurationItem} / {@link IntConfigurationItem} 标注的字段
 * 翻译成现有的 {@link BooleanOption} / {@link IntOption} 注册进功能。
 * <p>
 * 只要注册进 {@code configOptions}，持久化（FunctionConfig）与配置界面（ConfigMenuScreen）
 * 都会自动生效，不需要额外改动
 * <p>
 */
public final class AnnotatedOptions {
    private AnnotatedOptions() {
    }

    public static void apply(SymAbstractFunction fn) {
        // 已有的（手写 addOption 的）配置项 key，避免重复注册
        Set<String> usedKeys = new HashSet<>();
        for (ConfigOption option : fn.getConfigOptions()) {
            usedKeys.add(option.getKey());
        }

        for (Class<?> c = fn.getClass(); c != SymAbstractFunction.class && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                // 过滤掉 synthetic 字段和 static 字段
                if (field.isSynthetic() || Modifier.isStatic(modifiers)) {
                    continue;
                }

                BooleanConfigurationItem bool = field.getAnnotation(BooleanConfigurationItem.class);
                IntConfigurationItem integer = field.getAnnotation(IntConfigurationItem.class);
                if (bool == null && integer == null) {
                    continue;
                }

                if (bool != null && integer != null) {
                    warn(fn, field, "同一个字段不能同时标注 BoolConfigurationItem 和 IntConfigurationItem");
                    continue;
                }
                if (Modifier.isFinal(modifiers)) {
                    warn(fn, field, "配置字段不能是 final");
                    continue;
                }
                field.setAccessible(true);

                if (bool != null) {
                    if (field.getType() != boolean.class) {
                        warn(fn, field, "BoolConfigurationItem 只能标注 boolean 字段");
                        continue;
                    }
                    String key = keyOf(bool.key(), field);
                    if (!usedKeys.add(key)) {
                        warn(fn, field, "配置项 key 重复：" + key);
                        continue;
                    }
                    fn.registerOption(new BooleanOption(
                            key, labelOf(bool.label(), key), bool.description(),
                            () -> getBool(fn, field),
                            value -> setBool(fn, field, value),
                            bool.defaultValue()));
                } else {
                    if (field.getType() != int.class) {
                        warn(fn, field, "IntConfigurationItem 只能标注 int 字段");
                        continue;
                    }
                    String key = keyOf(integer.key(), field);
                    if (!usedKeys.add(key)) {
                        warn(fn, field, "配置项 key 重复：" + key);
                        continue;
                    }
                    fn.registerOption(new IntOption(
                            key, labelOf(integer.label(), key), integer.description(),
                            () -> getInt(fn, field),
                            value -> setInt(fn, field, value),
                            integer.min(), integer.max(), integer.step(), integer.defaultValue()));
                }
            }
        }
    }

    private static String keyOf(String value, Field field) {
        return value == null || value.isBlank() ? field.getName() : value;
    }

    private static String labelOf(String value, String key) {
        return value == null || value.isBlank() ? key : value;
    }

    private static void warn(SymAbstractFunction fn, Field field, String reason) {
        System.err.println("[SymBase] " + fn.getId() + " 的配置字段 " + field.getName() + " 已跳过：" + reason);
    }

    private static boolean getBool(SymAbstractFunction fn, Field field) {
        try {
            return field.getBoolean(fn);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("读取配置字段失败: " + field.getName(), e);
        }
    }

    private static void setBool(SymAbstractFunction fn, Field field, boolean value) {
        try {
            field.setBoolean(fn, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("写入配置字段失败: " + field.getName(), e);
        }
    }

    private static int getInt(SymAbstractFunction fn, Field field) {
        try {
            return field.getInt(fn);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("读取配置字段失败: " + field.getName(), e);
        }
    }

    private static void setInt(SymAbstractFunction fn, Field field, int value) {
        try {
            field.setInt(fn, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("写入配置字段失败: " + field.getName(), e);
        }
    }
}
