package com.symbase.registry;

import com.symbase.config.option.AnnotatedOptions;
import com.symbase.function.base.SymAbstractFunction;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 功能注册表
 */
public final class FunctionRegistry {
    private static final List<SymAbstractFunction> FUNCTIONS = new ArrayList<>();
    private static final List<Runnable> CHANGE_LISTENERS = new ArrayList<>();

    private FunctionRegistry() {
    }

    public static void register(SymAbstractFunction function) {
        for (SymAbstractFunction existing : FUNCTIONS) {
            if (existing.getId().equalsIgnoreCase(function.getId())) {
                throw new IllegalStateException("Duplicate function id: " + function.getId());
            }
        }
        FUNCTIONS.add(function);
        // 应用配置项注解
        AnnotatedOptions.apply(function);

        KeyMapping keyMapping = function.getKeyMapping();
        if (keyMapping != null) {
            KeyMappingHelper.registerKeyMapping(keyMapping);
        }
    }

    public static List<SymAbstractFunction> all() {
        // 按 ID 排序
        return FUNCTIONS.stream()
                .sorted(Comparator.comparing(SymAbstractFunction::getId))
                .toList();
    }

    public static void notifyChanged() {
        for (Runnable listener : List.copyOf(CHANGE_LISTENERS)) {
            listener.run();
        }
    }

    public static void addChangeListener(Runnable listener) {
        CHANGE_LISTENERS.add(listener);
    }
}

