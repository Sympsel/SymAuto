package com.symhud.function.container;
import com.symbase.annotation.BooleanConfigurationItem;

import com.symbase.function.base.SymAbstractFunction;
import com.symbase.function.util.Tooltip;
import com.symhud.gui.container.ContainerPanel;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.Minecraft;

public class FasterContainerPanelFunction extends SymAbstractFunction {
    public static final FasterContainerPanelFunction INSTANCE = new FasterContainerPanelFunction();

    @Getter
    @Setter
    @BooleanConfigurationItem(key = "bundle-panel-enabled", label = "收纳袋面板",
        description = "在容器界面显示收纳袋通用面板", defaultValue = true)
    private boolean bundlePanelEnabled;

    @Getter
    @Setter
    @BooleanConfigurationItem(key = "shulker-box-panel-enabled", label = "潜影盒面板",
        description = "在容器界面显示潜影盒通用面板；原版客户端不支持存取功能，因此只能用于预览", defaultValue = true)
    private boolean shulkerBoxPanelEnabled;

    @Getter
    @Setter
    @BooleanConfigurationItem(key = "highlight-container-contains-this-item", label = "高亮包含此物品的容器",
        description = "在容器界面高亮包含面板所选物品的容器", defaultValue = true)
    private boolean highlightContainerContainsThisItem;

    @Getter
    @Setter
    @BooleanConfigurationItem(key = "shift-and-left-click-swift-to-bundle", label = "Shift + 左键物品优先进入收纳袋",
        description = "背包界面 Shift + 左键物品优先进入收纳袋", defaultValue = true)
    private boolean shiftAndLeftClickSwiftToBundle;

    private FasterContainerPanelFunction() {
        super("faster-container-panel", "快捷容器面板");




    }

    @Override
    protected String tooltip() {
        return Tooltip.create()
                .line("在容器界面显示收纳袋/潜影盒通用面板")
                .toString();
    }

    @Override
    protected void onTrigger(Minecraft client) {
    }

    @Override
    protected void onDisable() {
        ContainerPanel.hide();
    }
}


