package com.symauto.function.auto;

import com.symbase.annotation.BooleanConfigurationItem;
import com.symbase.model.common.SymList;
import com.symauto.core.AutoFunctions;
import com.symbase.function.base.SymAbstractFunction;
import com.symbase.function.util.Tooltip;
import com.symauto.mixin.accessor.MinecraftAccessor;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

public class AutoAttackFunction extends SymAbstractFunction {
    public static final AutoAttackFunction INSTANCE = new AutoAttackFunction();

    @Getter
    private final SymList<EntityType<?>> blackList = addList(new SymList<EntityType<?>>("auto-attack-safety-blacklist", SymList.Type.BLACKLIST));

    /**
     * true=安全模式(防检测，有GUI不攻击)；false=危险模式(直发包，可后台挂机)
     */
    @Getter
    @Setter
    @BooleanConfigurationItem(
            key = "safe-mode", label = "安全模式（防检测）",
            description = "安全模式：有界面时不攻击，推荐；危险模式：直发攻击包，可后台挂机，会被反作弊检测，建议单人用",
            defaultValue = true
    )
    private boolean safeMode;


    private AutoAttackFunction() {
        super("auto-attack", "自动攻击");
        blackList.withDefaultItems(
                // 玩家
                EntityTypes.PLAYER,
                // 展示类
                EntityTypes.ITEM_FRAME,
                EntityTypes.GLOW_ITEM_FRAME,
                EntityTypes.PAINTING,
                // 村民
                EntityTypes.VILLAGER
        );
    }

    @Override
    protected void onTrigger(Minecraft client) {
        if (client.player.isCreative()) {
            return;
        }
        // 安全模式：有界面打开时不攻击（模拟真人在线操作，避免误伤/异常）
        if (safeMode && client.gui.screen() != null) {
            return;
        }
        if (client.player.isUsingItem() || isAutoEatActive()) {
            return;
        }
        if (client.player.getAttackStrengthScale(0f) < 1.0f) {
            return;
        }
        Entity target = client.crosshairPickEntity;
        if (target == null || !target.isAlive()) {
            return;
        }
        if (blackList.contains(target.getType())) {
            return;
        }
        if (safeMode) {
            ((MinecraftAccessor) client).invokeStartAttack();
        } else {
            client.gameMode.attack(client.player, target);
        }
    }

    @Override
    public String tooltip() {
        Tooltip tooltip = Tooltip.create();
        tooltip.line("自适应攻速的攻击");
        tooltip.line(ChatFormatting.YELLOW, "死亡时自动关闭");
        return tooltip.toString();
    }

    private boolean isAutoEatActive() {
        SymAbstractFunction autoEat = AutoFunctions.AUTO_EAT_FUNCTION;
        return autoEat.isEnable() && autoEat instanceof AutoEatFunction f && f.isEating();
    }
}
