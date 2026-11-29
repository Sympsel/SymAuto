package com.symauto.function.util;

import com.symauto.mixin.accessor.ClientLevelAccessor;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 破坏相关工具类
 */
public final class DestroyUtils {
    private DestroyUtils() {
    }

    /** 自动化破坏期间置位，避免被“锁定 Y 轴”之类的玩家操作拦截逻辑当成手动挖掘 */
    @Getter
    private static boolean automatedBreak;

    /** 最近一次自动化破坏的世界时间，供光照类功能避让（方块被挖掉后光照要过几 tick 才同步） */
    @Getter
    private static long lastBreakGameTime = Long.MIN_VALUE;

    private static void markBreak(Minecraft client) {
        if (client.level != null) {
            lastBreakGameTime = client.level.getGameTime();
        }
    }

    /**
     * 方块本身是否可破坏：非空气、硬度 >= 0、当前手持物有挖掘进度
     */
    public static boolean canBreak(Minecraft client, BlockPos pos) {
        if (client == null || client.level == null || client.player == null || pos == null) {
            return false;
        }
        BlockState state = client.level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        if (state.getDestroySpeed(client.level, pos) < 0.0F) {
            return false;
        }
        return state.getDestroyProgress(client.player, client.level, pos) > 0.0F;
    }

    /**
     * 当前手持物下能否一瞬破坏
     */
    public static boolean canBreakInstantly(Minecraft client, BlockPos pos) {
        if (client == null || client.level == null || client.player == null || pos == null) {
            return false;
        }
        return client.level.getBlockState(pos)
                .getDestroyProgress(client.player, client.level, pos) >= 1.0F;
    }

    /**
     * 秒破：带方块状态预测，避免服务端回滚
     *
     * @return 是否成功发出破坏
     */
    public static boolean instantBreak(Minecraft client, BlockPos pos, Direction face) {
        if (client == null || client.level == null || client.gameMode == null
                || client.getConnection() == null || pos == null) {
            return false;
        }
        var handler = ((ClientLevelAccessor) client.level).symauto$getBlockStatePredictionHandler();
        try (var ignored = handler.startPredicting()) {
            int sequence = handler.currentSequence();
            if (!client.gameMode.destroyBlock(pos)) {
                return false;
            }
            client.getConnection().send(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, pos, face, sequence));
            markBreak(client);
            return true;
        }
    }

    /**
     * 开始挖掘,设置自动化标记，并挥手
     */
    public static boolean startBreak(Minecraft client, BlockPos pos, Direction face) {
        if (client == null || client.gameMode == null || client.player == null || pos == null) {
            return false;
        }
        boolean started;
        automatedBreak = true;
        try {
            started = client.gameMode.startDestroyBlock(pos, face);
        } finally {
            automatedBreak = false;
        }
        client.player.swing(InteractionHand.MAIN_HAND);
        markBreak(client);
        return started;
    }

    /**
     * 继续挖掘当前方块
     */
    public static boolean continueBreak(Minecraft client, BlockPos pos, Direction face) {
        if (client == null || client.gameMode == null || pos == null) {
            return false;
        }
        automatedBreak = true;
        try {
            return client.gameMode.continueDestroyBlock(pos, face);
        } finally {
            automatedBreak = false;
        }
    }

    /**
     * 停止挖掘
     */
    public static void stopBreak(Minecraft client) {
        if (client != null && client.gameMode != null) {
            client.gameMode.stopDestroyBlock();
        }
    }

    /**
     * 留出 10% 工具保护余量，避免工具直接爆掉
     */
    public static int durabilityBudget(ItemStack stack) {
        if (stack == null || !stack.isDamageableItem()) {
            return Integer.MAX_VALUE;
        }
        int max = stack.getMaxDamage();
        int remaining = max - stack.getDamageValue();
        return Math.max(0, remaining - (int) (max * 0.1f));
    }
}
