package com.symbase.annotation;


import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface IntConfigurationItem {
    /**
     * 配置项键
     */
    String key();

    /**
     * 配置项名称
     */
    String label();

    /**
     * 配置项描述
     */
    String description();

    /**
     * 配置项最小值
     */
    int min();

    /**
     * 配置项最大值
     */
    int max();

    /**
     * 配置项步长
     */
    int step() default 1;

    /**
     * 配置项默认值
     */
    int defaultValue();
}
