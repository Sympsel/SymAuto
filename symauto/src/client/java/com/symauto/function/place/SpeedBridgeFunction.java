package com.symauto.function.place;

import com.symauto.core.AutoFunctions;
import com.symauto.function.util.DestroyUtils;
import com.symauto.function.util.PlaceUtils;
import com.symbase.config.option.BooleanOption;
import com.symbase.config.option.IntOption;
import com.symbase.function.base.SymAbstractFunction;
import com.symbase.model.common.SymList;
import com.symauto.function.auto.AutoEatFunction;
import com.symbase.function.util.Tooltip;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class SpeedBridgeFunction extends SymAbstractFunction {
    public static final SpeedBridgeFunction INSTANCE = new SpeedBridgeFunction();

    @Getter
    @Setter
    private boolean enableFakeSneakPlace;

    @Getter
    @Setter
    private boolean enableFakeSneak;

    @Getter
    private final SymList<Block> BREAK_LIST;

    @Getter
    @Setter
    private boolean enableBreakWhitelist = true;

    @Getter
    @Setter
    private boolean frostWalkerMode;

    /** 冰霜行者模式的扩散半径 */
    @Getter
    @Setter
    private int frostWalkerRadius = 2;

    /** 冰霜行者模式每 tick 最多放置的方块数 */
    @Getter
    @Setter
    private int frostWalkerMaxPerTick = 16;

    private int tickCounter = 0;
    private final int placeInterval = 1;

    /** 冰霜行者模式下锁定的搭路平面 */
    private int frostWalkerY = Integer.MIN_VALUE;

    private SpeedBridgeFunction() {
        super("speed_bridge", "快捷搭路");
        BREAK_LIST = new SymList<>(getId(), SymList.Type.WHITELIST);
        BREAK_LIST.withDefaultItems(
                Blocks.DANDELION,
                Blocks.POPPY,
                Blocks.BLUE_ORCHID,
                Blocks.ALLIUM,
                Blocks.AZURE_BLUET,
                Blocks.RED_TULIP,
                Blocks.ORANGE_TULIP,
                Blocks.WHITE_TULIP,
                Blocks.PINK_TULIP,
                Blocks.OXEYE_DAISY,
                Blocks.CORNFLOWER,
                Blocks.LILY_OF_THE_VALLEY,
                Blocks.WITHER_ROSE,
                Blocks.TORCHFLOWER,
                Blocks.SUNFLOWER,
                Blocks.LILAC,
                Blocks.ROSE_BUSH,
                Blocks.PEONY,
                Blocks.PITCHER_PLANT,
                Blocks.SHORT_GRASS,
                Blocks.TALL_GRASS,
                Blocks.FERN,
                Blocks.LARGE_FERN,
                Blocks.DEAD_BUSH,
                Blocks.LILY_PAD,
                Blocks.KELP,
                Blocks.KELP_PLANT,
                Blocks.SEAGRASS,
                Blocks.TALL_SEAGRASS,
                Blocks.TORCH,
                Blocks.SOUL_TORCH,
                Blocks.WALL_TORCH,
                Blocks.SOUL_WALL_TORCH,
                Blocks.SWEET_BERRY_BUSH,
                Blocks.CAVE_VINES,
                Blocks.CAVE_VINES_PLANT
        );
        addOption(new BooleanOption("fake_sneak_place", "伪潜行放置",
                "放置时临时潜行，避免打开容器界面",
                this::isEnableFakeSneakPlace, this::setEnableFakeSneakPlace, true));
        addOption(new BooleanOption("fake_sneak", "伪潜行",
                "始终保持潜行状态",
                this::isEnableFakeSneak, this::setEnableFakeSneak, false));
        addOption(new BooleanOption("enable_break_whitelist", "破坏障碍白名单",
                "关闭后不破坏任何阻挡放置的方块",
                this::isEnableBreakWhitelist, this::setEnableBreakWhitelist, true));
        addOption(new BooleanOption("frost_walker_mode", "冰霜行者模式",
                "在脚下平面按半径向四周扩散放置",
                this::isFrostWalkerMode, this::setFrostWalkerMode, false));
        addOption(new IntOption("frost_walker_radius", "冰霜行者扩散半径",
                "扩散半径，正方形区域",
                this::getFrostWalkerRadius, this::setFrostWalkerRadius, 1, 6, 1));
        addOption(new IntOption("frost_walker_max_per_tick", "冰霜行者每tick最大放置数",
                "每 tick 最多放置的方块数",
                this::getFrostWalkerMaxPerTick, this::setFrostWalkerMaxPerTick, 1, 64, 1));
    }

    @Override
    protected String tooltip() {
        return Tooltip.create()
                .line("移动时在脚下补方块，支持完整方块、上半砖和下半砖")
                .keyValueLine("伪潜行放置", enableFakeSneakPlace ? "是" : "否")
                .keyValueLine("伪潜行", enableFakeSneak ? "是" : "否")
                .keyValueLine("破坏障碍白名单", enableBreakWhitelist ? "启用（" + BREAK_LIST.size() + "）" : "禁用")
                .keyValueLine("冰霜行者模式", frostWalkerMode ? "是" : "否")
                .keyValueLine("冰霜行者扩散半径", String.valueOf(frostWalkerRadius))
                .display(BREAK_LIST, block -> block.getName().getString())
                .toString();
    }

    @Override
    public void onPlayerChanged(Minecraft client) {
        frostWalkerY = Integer.MIN_VALUE;
        tickCounter = 0;
    }

    @Override
    protected void onTrigger(Minecraft client) {
        if (client.player == null) {
            return;
        }
        if (client.gui.screen() != null) {
            return;
        }

        if (!client.player.onGround()) {
            return;
        }

        if (isAutoEatActive(client)) {
            return;
        }
        if (!(client.player.getMainHandItem().getItem() instanceof BlockItem blockItem)) {
            return;
        }
        if (++tickCounter < placeInterval) {
            return;
        }
        tickCounter = 0;
        // 冰霜行者模式：站立时刷新搭路平面
        if (frostWalkerMode) {
            if (client.player.onGround()) {
                frostWalkerY = BlockPos.containing(
                        client.player.getX(),
                        client.player.getY() - 1.0E-4,
                        client.player.getZ()).getY();
            }
        } else {
            frostWalkerY = Integer.MIN_VALUE;
        }
        placeBridgeBlock(client, blockItem);
        // 冰霜行者模式：在原路径之外，向脚下平面四周扩散铺开
        if (frostWalkerMode) {
            spreadFrostWalker(client, blockItem);
        }
    }

    /**
     * 冰霜行者式扩散放置：以脚下平面为中心，按半径把所有“可替换方块”
     */
    private void spreadFrostWalker(Minecraft client, BlockItem blockItem) {
        if (client.player == null || client.level == null || client.gameMode == null) {
            return;
        }
        BlockPos center = bridgeTarget(client);
        int radius = Math.max(1, frostWalkerRadius);
        double reach = client.player.blockInteractionRange();
        // 沿用原有逻辑：只有半砖需要按站立高度区分上下半
        Half half = blockItem.getBlock() instanceof SlabBlock ? PlaceUtils.desiredHalf(client) : null;

        List<BlockPos> targets = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))) {
            Vec3 hitPos = Vec3.atCenterOf(pos);
            if (!PlaceUtils.withinReach(client, hitPos, reach)) {
                continue;
            }
            BlockState state = client.level.getBlockState(pos);
            if (!state.canBeReplaced() && !isBreakTarget(client, pos, state)) {
                continue;
            }
            targets.add(pos.immutable());
        }
        if (targets.isEmpty()) {
            return;
        }
        // 近处优先，保证脚下先铺
        targets.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));

        int budget = Math.min(frostWalkerMaxPerTick, targets.size());
        for (int i = 0; i < budget; i++) {
            if (!(client.player.getMainHandItem().getItem() instanceof BlockItem)) {
                // todo 下一 tick 补给逻辑
                break;
            }
            BlockPos pos = targets.get(i);
            BlockState state = client.level.getBlockState(pos);
            if (isBreakTarget(client, pos, state)) {
                breakBlock(client, pos);
                state = client.level.getBlockState(pos);
            }
            if (!state.canBeReplaced()) {
                continue;
            }
            BlockHitResult hit = PlaceUtils.buildPlaceHit(client, pos, reach, half);
            if (hit == null) {
                continue;
            }
            // 扩散不伪潜行，避免每格多发两个输入包
            PlaceUtils.useOn(client, hit, InteractionHand.MAIN_HAND);
        }
    }

    private boolean isAutoEatActive(Minecraft client) {
        SymAbstractFunction autoEat = AutoFunctions.AUTO_EAT_FUNCTION;
        return (autoEat instanceof AutoEatFunction f && f.isEating())
                || (client.player != null && client.player.isUsingItem());
    }

    private void placeBridgeBlock(Minecraft client, BlockItem blockItem) {
        if (client.player == null || client.level == null) {
            return;
        }
        BlockPos target = bridgeTarget(client);
        if (isOccupied(target, client)) {
            return;
        }
        double reach = client.player.blockInteractionRange();
        if (!PlaceUtils.withinReach(client, Vec3.atCenterOf(target), reach)) {
            return;
        }
        Block block = blockItem.getBlock();

        // 活板门：只有脚底高度为整（站在整格方块上）时才放上半，
        // 其余情况沿用原有逻辑（水平点面放出来就是下半）
        if (block instanceof TrapDoorBlock) {
            if (isFeetOnIntegerHeight(client)) {
                BlockHitResult topHit = PlaceUtils.findPlaceHit(blockItem, client, target, reach,
                        Half.TOP, state -> state.hasProperty(TrapDoorBlock.HALF)
                                && state.getValue(TrapDoorBlock.HALF) == Half.TOP);
                if (topHit != null) {
                    PlaceUtils.place(client, topHit, isFakeSneakPlace(client));
                }
                return;
            }
            BlockHitResult hit = PlaceUtils.buildPlaceHit(client, target, reach, null);
            if (hit != null) {
                PlaceUtils.place(client, hit, isFakeSneakPlace(client));
            }
            return;
        }

        // 半砖：按站立高度选上下半（原有逻辑）；其它方块不约束
        Half half = block instanceof SlabBlock ? PlaceUtils.desiredHalf(client) : null;
        BlockHitResult hit = PlaceUtils.buildPlaceHit(client, target, reach, half);
        if (hit != null) {
            PlaceUtils.place(client, hit, isFakeSneakPlace(client));
        }
    }

    /**
     * 脚底高度是否为整（站在整格方块/上半砖上），留一点浮点误差
     */
    private static boolean isFeetOnIntegerHeight(Minecraft client) {
        double feetY = client.player.getY();
        double fraction = feetY - Math.floor(feetY);
        return fraction < 0.02 || fraction > 0.98;
    }

    /** 是否伪潜行放置 */
    private boolean isFakeSneakPlace(Minecraft client) {
        return (enableFakeSneakPlace || enableFakeSneak) && client.player != null;
    }

    /**
     * 玩家脚下要放置的方块位置
     */
    private BlockPos bridgeTarget(Minecraft client) {
        BlockPos feet = BlockPos.containing(
                client.player.getX(),
                client.player.getY() - 1.0E-4,
                client.player.getZ()
        );
        if (frostWalkerMode && frostWalkerY != Integer.MIN_VALUE) {
            return new BlockPos(feet.getX(), frostWalkerY, feet.getZ());
        }
        return feet;
    }

    private boolean isOccupied(BlockPos pos, Minecraft client) {
        if (client.level == null) {
            return true;
        }
        BlockState state = client.level.getBlockState(pos);
        if (isBreakTarget(client, pos, state)) {
            breakBlock(client, pos);
            state = client.level.getBlockState(pos);
            if (state.isAir()) {
                return false;
            }
        }
        return !state.isAir() && !state.canBeReplaced();
    }

    private boolean isBreakTarget(Minecraft client, BlockPos pos, BlockState state) {
        return enableBreakWhitelist
                && BREAK_LIST.contains(state.getBlock())
                && DestroyUtils.canBreakInstantly(client, pos);
    }

    private void breakBlock(Minecraft client, BlockPos pos) {
        DestroyUtils.startBreak(client, pos, Direction.UP);
    }
}





