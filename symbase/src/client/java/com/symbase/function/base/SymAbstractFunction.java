package com.symbase.function.base;

import com.symbase.config.option.ConfigOption;
import com.symbase.core.SymFunctionTags;
import com.symbase.model.common.SymList;
import com.symbase.model.common.TagList;
import com.symbase.registry.FunctionRegistry;
import com.symbase.function.util.Tooltip;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public abstract class SymAbstractFunction {
    private static final Map<Class<?>, SymAbstractFunction> REGISTRY = new ConcurrentHashMap<>();

    @Getter
    private final String id;
    @Getter
    private final String name;
    @Setter
    private String baseToolTip;
    @Getter
    private boolean enable = false;

    // 标签 - 用于分类
    @Getter
    protected TagList tags = new TagList();

    // 可配置项
    @Getter
    private final List<ConfigOption> configOptions = new ArrayList<>();

    // 黑白名单（用于 tooltip 自动展示）
    @Getter
    private final List<SymList<?>> lists = new ArrayList<>();

    public enum ScreenContext {
        NO_SCREEN, //无界面
        ANY_SCREEN, // 任意 Screen
        CONTAINER_SCREEN // 抽象容器界面
    }

    protected SymAbstractFunction(String id, String name, String baseToolTip) {
        this.id = id;
        this.name = name;
        this.baseToolTip = baseToolTip;
        if (REGISTRY.putIfAbsent(getClass(), this) != null) {
            throw new IllegalStateException(
                    getClass().getName() + "已存在实例");
        }
    }

    protected SymAbstractFunction(String id, String name) {
        this(id, name, "");
    }

    public static <T extends SymAbstractFunction> T of(Class<T> clazz) {
        SymAbstractFunction f = REGISTRY.get(clazz);
        if (f == null) {
            throw new IllegalArgumentException(
                    clazz.getName() + "未初始化");
        }
        return clazz.cast(f);
    }

    protected abstract void onTrigger(Minecraft client);

    public @Nullable KeyMapping getKeyMapping() {
        return null;
    }

    public boolean requireCtrl() {
        return false;
    }

    public boolean requireShift() {
        return false;
    }

    public ScreenContext requireScreenContext() {
        return ScreenContext.NO_SCREEN;
    }

    public void onKeyAction(Minecraft client) {
        onTrigger(client);
    }

    /**
     * 容器界面鼠标点击拦截
     * @return 是否放行其余逻辑
     */
    public boolean allowContainerMouseClick(Minecraft client,
                                            AbstractContainerScreen<?> screen,
                                            double mouseX, double mouseY, int button) {
        return true;
    }

    public boolean allowContainerKeyPress(Minecraft client,
                                          AbstractContainerScreen<?> screen,
                                          int keyCode, int scanCode, int modifiers) {
        return true;
    }

    public void tick() {
        if (!isEnable()) return;
        onTrigger(Minecraft.getInstance());
    }

    public void toggle() {
        setEnable(!enable);
    }

    public Set<Class<? extends SymAbstractFunction>> getConflicts() {
        return Collections.emptySet();
    }

    protected void onDisable() {
    }

    /**
     * 玩家切换时执行，包括但不限于死亡、重生、切换维度、切换世界等
     */
    public void onPlayerChanged(Minecraft client) {
    }

    /**
     * 客户端关闭时运行时清理
     */
    public void cleanupOnShutdown() {
        if (enable) {
            onDisable();
        }
    }

    public void setEnable(boolean enable) {
        if (this.enable && !enable) {
            onDisable();
        }
        if (enable && !this.enable) {
            disableConflicts();
        }
        this.enable = enable;
    }

    /**
     * 遍历所有已注册功能，关闭与当前功能冲突且已启用的项
     * 采用双向判定：只要任意一方声明了冲突即生效
     */
    private void disableConflicts() {
        Set<Class<? extends SymAbstractFunction>> mine = getConflicts();
        for (SymAbstractFunction other : FunctionRegistry.all()) {
            if (other == this || !other.isEnable()) {
                continue;
            }
            boolean conflict = mine.contains(other.getClass())
                    || other.getConflicts().contains(this.getClass());
            if (conflict) {
                other.setEnable(false);
            }
        }
    }

    public SymAbstractFunction addTag(int tag) {
        tags.addTag(tag);
        return this;
    }

    public boolean hasTag(int tag) {
        return tags.has(tag);
    }

    protected SymAbstractFunction addOption(ConfigOption option) {
        configOptions.add(option);
        option.reset();
        return this;
    }

    /**
     * 注册一个配置项，供注解扫描（AnnotatedOptions）等外部代码调用
     */
    public SymAbstractFunction registerOption(ConfigOption option) {
        return addOption(option);
    }

    /**
     * 注册一个黑白名单，注册后 tooltip 会自动展示它
     */
    protected <T> SymList<T> addList(SymList<T> list) {
        if (list != null) {
            lists.add(list);
        }
        return list;
    }

    /** 切换某分类的归属 */
    public void toggleTag(int tag) {
        tags.toggle(tag);
    }

    /** 显式设置某分类的归属 */
    public void setTag(int tag, boolean value) {
        tags.set(tag, value);
    }

    /** 导出当前归类 */
    public int[] getTagArray() {
        return tags.toIntArray();
    }

    public void resetTags(int[] tagArray) {
        tags.replaceAll(tagArray);
    }

    public boolean hasConfig() {
        return !configOptions.isEmpty();
    }

    public String tooltipLineIfConfigurable() {
        if (hasConfigScreen() && hasConfig()) {
            return "左键切换开启状态，右键进入配置菜单，中键打开管理界面";
        }
        if (hasConfigScreen()) {
            return "左键切换开启状态，中键打开管理界面";
        }
        return hasConfig()
                ? "左键切换开启状态，右键进入配置菜单"
                : "左键切换开启状态";
    }

    public final String getTooltip() {
        Tooltip tooltip = Tooltip.create()
                .line(ChatFormatting.GOLD, tooltipLineIfConfigurable());
        if (hasTag(SymFunctionTags.COLLECTION)) {
            tooltip.line(ChatFormatting.GREEN, "☆ 已收藏");
        }
        String desc = tooltip();
        if (desc != null && !desc.isBlank()) {
            tooltip.line(desc);
        }
        // 配置项自动装配：label: 当前值
        for (ConfigOption option : configOptions) {
            tooltip.keyValueLine(option.getLabel(), option.displayValue());
        }
        // 黑白名单自动装配
        for (SymList<?> list : lists) {
            tooltip.display(list);
        }
        return tooltip.toString();
    }

    protected String tooltip() {
        return baseToolTip;
    }

    public boolean hasConfigScreen() {
        return false;
    }

    public Screen createConfigScreen(Screen parent) {
        return null;
    }
}
