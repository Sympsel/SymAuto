package com.symhud.function.highlight;
import com.symbase.annotation.BooleanConfigurationItem;

import com.symbase.function.util.Tooltip;
import com.symbase.model.common.SymList;
import com.symhud.function.highlight.base.HighLightFunction;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.TeamColor;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

public class HighLightItemDropFunction extends HighLightFunction {
    public static final HighLightItemDropFunction INSTANCE = new HighLightItemDropFunction();
    @Getter
    @Setter
    @BooleanConfigurationItem(key = "only-whitelist", label = "仅高亮白名单物品",
        description = "只高亮白名单内的物品", defaultValue = false)
    private boolean onlyWhitelist;
    @Getter
    private final SymList<Item> whiteList;
    @Getter
    private final SymList<Item> blackList;

    private HighLightItemDropFunction() {
        super("high-light-item-drop", "高亮周围掉落物", SCAN_RADIUS);
        whiteList = addList(new SymList<Item>(getId(), SymList.Type.WHITELIST));
        blackList = addList(new SymList<Item>(getId(), SymList.Type.BLACKLIST));


    }

    @Override
    protected String tooltip() {
        return Tooltip.create()
                .line("高亮扫描矩形范围内的物品掉落物")
                .toString();
    }

    @Override
    protected @Nullable Set<UUID> collectGlowIds(Minecraft client) {
        return scan(client, ItemEntity.class, this::shouldHighlight);
    }

    private boolean shouldHighlight(ItemEntity item) {
        if (item.isRemoved()) {
            return false;
        }
        ItemStack stack = item.getItem();
        if (stack.isEmpty()) {
            return false;
        }
        // 黑名单一律不高亮
        if (blackList.contains(stack.getItem())) {
            return false;
        }
        return !onlyWhitelist || whiteList.contains(stack.getItem());
    }

    @Override
    protected TeamColor glowColor() {
        return TeamColor.GOLD;
    }
}
