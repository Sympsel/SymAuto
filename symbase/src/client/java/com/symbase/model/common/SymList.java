package com.symbase.model.common;

import lombok.Getter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

public class SymList<T> {
    @Getter
    private final String functionId;
    @Getter
    private final Set<T> list;
    @Getter
    private final String type;
    /** 展示名（可选），未设置时按类型显示“白名单/黑名单” */
    @Getter
    private String label;
    /** 单个条目的展示文本（可选），未设置时自动按方块/物品/实体类型取名 */
    @Getter
    private Function<T, String> namer;

    public static class Type {
        public static final String BLACKLIST = "blacklist";
        public static final String WHITELIST = "whitelist";
    }

    public SymList(String functionId, String type) {
        this.functionId = functionId;
        this.type = type;
        list = new HashSet<>();
    }

    /** 自定义展示名 */
    public SymList<T> withLabel(String label) {
        this.label = label;
        return this;
    }

    /** 自定义单个条目的展示文本 */
    public SymList<T> withNamer(Function<T, String> namer) {
        this.namer = namer;
        return this;
    }

    /** 展示用名单名 */
    public String displayLabel() {
        if (label != null && !label.isBlank()) {
            return label;
        }
        return Type.BLACKLIST.equals(type) ? "黑名单" : "白名单";
    }

    /** 展示单个条目 */
    public String displayEntry(T value) {
        if (namer != null) {
            return namer.apply(value);
        }
        if (value instanceof Block block) {
            return block.getName().getString();
        }
        if (value instanceof Item item) {
            return Component.translatable(item.getDescriptionId()).getString();
        }
        if (value instanceof EntityType<?> entityType) {
            return Component.translatable(entityType.getDescriptionId()).getString();
        }
        return String.valueOf(value);
    }

    /**
     * 添加默认项
     *
     * @param items 条目
     */
    public SymList<T> withDefaultItems(T... items) {
        Collections.addAll(list, items);
        return this;
    }

    public SymList<T> withDefaultItems(List<T> items) {
        list.addAll(items);
        return this;
    }

    public void add(T item) {
        list.add(item);
    }

    public void remove(T item) {
        list.remove(item);
    }

    public boolean contains(T item) {
        return list.contains(item);
    }

    public int size() {
        return list.size();
    }

    public void clear() {
        list.clear();
    }

    public boolean isEmpty() {
        return list.isEmpty();
    }
}



