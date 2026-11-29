package com.symhud.function.highlight;
import com.symbase.annotation.BooleanConfigurationItem;

import com.symhud.function.highlight.base.HighLightFunction;
import com.symbase.function.util.Tooltip;
import com.symbase.model.common.SymList;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.TeamColor;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

public class HighLightMasterFunction extends HighLightFunction {
    public static final HighLightMasterFunction INSTANCE = new HighLightMasterFunction();
    // 配置项：是否仅在主手持有武器时才高亮
    @Getter
    @Setter
    @BooleanConfigurationItem(key = "only-when-holding-weapon", label = "仅在主手持有武器时高亮",
        description = "只在主手持有武器时高亮", defaultValue = false)
    private boolean onlyWhenHoldingWeapon;

    private static final Set<TagKey<Item>> WEAPON_TAGS = Set.of(
            ItemTags.SWORDS,
            ItemTags.AXES,
            ItemTags.SPEARS, // 矛
            ItemTags.MACE_ENCHANTABLE // 重锤
    );

    private static final Set<Item> WEAPON_ITEMS = Set.of(
            Items.BOW,
            Items.CROSSBOW, // 弩
            Items.TRIDENT // 三叉戟
    );
    // 黑白名单
    @Getter
    private final SymList<EntityType<?>> blackList;
    @Getter
    private final SymList<EntityType<?>> whiteList;

    private HighLightMasterFunction() {
        super("high-light-master", "高亮周围敌对生物", SCAN_RADIUS);
        blackList = addList(new SymList<EntityType<?>>(getId(), SymList.Type.BLACKLIST));
        whiteList = addList(new SymList<EntityType<?>>(getId(), SymList.Type.WHITELIST));
        blackList.withDefaultItems(
                EntityTypes.ZOMBIFIED_PIGLIN, // 僵尸猪灵
                EntityTypes.PIGLIN // 猪灵
        );
        whiteList.withDefaultItems(
                EntityTypes.WARDEN // 监守者（不属于怪物分类，强制高亮）
        );


    }

    @Override
    protected String tooltip() {
        return Tooltip.create()
                .line("高亮矩形范围内分类为敌对的怪物")
                .toString();
    }

    @Override
    protected @Nullable Set<UUID> collectGlowIds(Minecraft client) {
        if (onlyWhenHoldingWeapon && !isHoldingWeapon(client.player.getMainHandItem())) {
            return Set.of();
        }
        return scan(client, Mob.class, this::shouldHighlight);
    }

    private static boolean isHoldingWeapon(ItemStack stack) {
        return WEAPON_TAGS.stream().anyMatch(stack::is)
                || WEAPON_ITEMS.contains(stack.getItem());
    }

    private boolean shouldHighlight(Mob mob) {
        EntityType<?> type = mob.getType();
        if (blackList.contains(type)) {
            return false;
        }
        if (whiteList.contains(type)) {
            return true;
        }
        return type.getCategory() == MobCategory.MONSTER;
    }

    @Override
    protected TeamColor glowColor() {
        return TeamColor.RED;
    }
}


