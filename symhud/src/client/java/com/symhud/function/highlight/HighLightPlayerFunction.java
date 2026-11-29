package com.symhud.function.highlight;
import com.symbase.annotation.BooleanConfigurationItem;

import com.symhud.function.highlight.base.HighLightFunction;
import com.symbase.function.util.Tooltip;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.TeamColor;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class HighLightPlayerFunction extends HighLightFunction {
    public static final HighLightPlayerFunction INSTANCE = new HighLightPlayerFunction();

    @Getter
    private final TeamColor highlightColor = TeamColor.DARK_GREEN;

    @Getter
    @Setter
    @BooleanConfigurationItem(key = "highlight-self", label = "高亮自己",
        description = "是否也高亮自己", defaultValue = false)
    private boolean highlightSelf = false;

    @Getter
    private final Map<UUID, String> revealedIds = new HashMap<>();

    private HighLightPlayerFunction() {
        super("high-light-player",
                "高亮矩形范围内玩家",
                SCAN_RADIUS,
                Tooltip.create()
                        .line("高亮范围内除自己以外的其他玩家")
                        .line(ChatFormatting.GRAY, "可以高亮隐身玩家，并为其单独渲染了HUD")
                        .line(ChatFormatting.RED, "本质透视，有反作弊服务器慎用")
                        .toString());


    }

    @Override
    protected String tooltip() {
        return Tooltip.create()
                .line("高亮范围格内的玩家")
                .line(ChatFormatting.GRAY, "可以高亮隐身玩家，并为其单独渲染了HUD")
                .line(ChatFormatting.RED, "本质透视，有反作弊服务器慎用")
                .toString();
    }

    @Override
    protected @Nullable Set<UUID> collectGlowIds(Minecraft client) {
        UUID self = client.player.getUUID();
        revealedIds.clear();
        Set<UUID> out = new HashSet<>();
        for (Player p : client.level.getEntitiesOfClass(Player.class,
                client.player.getBoundingBox().inflate(getScanRadius()))) {
            if (!p.isAlive()) continue;
            if (!highlightSelf && p.getUUID().equals(self)) continue;
            // 所有玩家都进入高亮集合
            out.add(p.getUUID());
            // 仅隐身玩家额外登记，用于绘制蓝色浮空名字
            if (p.isInvisible() && p instanceof AbstractClientPlayer acp) {
                revealedIds.put(p.getUUID(), acp.getGameProfile().name());
            }
        }
        return out;
    }

    @Override
    protected TeamColor glowColor() {
        return highlightColor;
    }

    @Override
    protected boolean hideNameTag() {
        return true;
    }
}

