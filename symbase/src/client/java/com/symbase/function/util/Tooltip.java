package com.symbase.function.util;

import com.symbase.model.common.SymList;
import net.minecraft.ChatFormatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public class Tooltip {
    private final List<String> lines = new ArrayList<>();
    private Tooltip() {

    }

    public static Tooltip create() {
        return new Tooltip();
    }

    public Tooltip append(Tooltip tooltip) {
        lines.addAll(tooltip.lines);
        return this;
    }

    // 追加一行普通文本
    public Tooltip line(String text) {
        if (text != null && !text.isEmpty()) {
            lines.add(text);
        }
        return this;
    }

    // 追加一行着色文本
    public Tooltip line(ChatFormatting color, String text) {
        if (text == null || text.isEmpty()) {
            return this;
        }
        return line(color + text + ChatFormatting.RESET);
    }

    // 追加一行缩进文本
    public Tooltip line(int indent, String text) {
        if (text == null || text.isEmpty()) {
            return this;
        }
        return line(" ".repeat(Math.max(0, indent)) + text);
    }

    // 组合追加一行着色的缩进文本
    public Tooltip line(int indent, ChatFormatting color, String text) {
        if (text == null || text.isEmpty()) {
            return this;
        }
        return line(" ".repeat(Math.max(0, indent)) + color + text + ChatFormatting.RESET);
    }

    // 插入一个空行
    public Tooltip blank() {
        lines.add("");
        return this;
    }

    // 插入到第一行
    public Tooltip prepend(String text) {
        if (text != null && !text.isEmpty()) {
            lines.addFirst(text);
        }
        return this;
    }

    /**
     * 追加一行着色的键值对文本
     */
    public Tooltip keyValueLine(ChatFormatting keyColor, String key, ChatFormatting valueColor, String value) {
        return line(keyColor.toString() + key + ChatFormatting.RESET + ": " + valueColor.toString() + value + ChatFormatting.RESET);
    }

    public Tooltip keyValueLine(String key, String value) {
        return keyValueLine(ChatFormatting.YELLOW, key, ChatFormatting.GRAY, value);
    }

    /**
     * 空行
     */
    public Tooltip newline() {
        return line("");
    }

    /**
     * 展示黑白/名单（标签与条目名由 {@link SymList} 自己决定）
     */
    public Tooltip display(SymList<?> list) {
        return displayAny(list);
    }

    private <T> Tooltip displayAny(SymList<T> list) {
        return display(list, list::displayEntry);
    }

    /**
     * 展示黑白/名单
     *
     * @param toLabel 单个条目的展示文本转换
     */
    public <T> Tooltip display(SymList<T> list, Function<T, String> toLabel) {
        Tooltip tooltip = Tooltip.create();
        tooltip.newline();
        tooltip.line(ChatFormatting.DARK_BLUE, list.displayLabel());
        if (list.isEmpty()) {
            tooltip.line(ChatFormatting.GRAY, " 无");
        } else {
            int shown = 0;
            for (T value : list.getList()) {
                if (shown >= 5) {
                    break;
                }
                tooltip.line(ChatFormatting.GRAY, " " + toLabel.apply(value));
                shown++;
            }
            if (list.size() > 5) {
                tooltip.line(ChatFormatting.GRAY, "。。。共" + list.size() + "项");
            }
        }
        return this.append(tooltip);
    }

    public boolean isEmpty() {
        return lines.isEmpty();
    }

    public Tooltip clear() {
        lines.clear();
        return this;
    }

    @Override
    public String toString() {
        return String.join("\n", lines);
    }
}


