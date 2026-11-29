package com.symauto.function.auto;

import com.symauto.core.Constants;
import com.symauto.function.util.DestroyUtils;
import com.symauto.function.util.PlaceUtils;
import com.symauto.function.util.ScanUtils;
import com.symbase.config.option.BooleanOption;
import com.symbase.config.option.IntOption;
import com.symbase.function.base.SymAbstractFunction;
import com.symbase.function.util.ClientGuard;
import com.symbase.function.util.Tooltip;
import com.symbase.model.common.SymList;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.references.BlockItemId;
import net.minecraft.references.BlockItemIds;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class AutoPlaceLightSourceFunction extends SymAbstractFunction {
    public static final AutoPlaceLightSourceFunction INSTANCE = new AutoPlaceLightSourceFunction();
    private static final int PLACE_INTERVAL_TICKS = 4;
    /** 放不下的位置拉黑多久（tick），过期后允许重试 */
    private static final int FAILED_TARGET_TTL_TICKS = 100;
    /** 切出/切回物品后等服务器同步手持物的 tick 数 */
    private static final int TORCH_SWITCH_WAIT_TICKS = 3;
    /** 等手持物同步的超时（tick），超时放弃并切回 */
    private static final int TORCH_TIMEOUT_TICKS = 20;
    /** 一次插火把流程结束后的冷却，避免来回切 */
    private static final int TORCH_COOLDOWN_TICKS = 10;
    /** 挖掘/攻击之后等待光照同步的 tick 数，避免刚挖掉的方块被当成"暗处" */
    private static final int ACTION_SETTLE_TICKS = 10;

    private enum TorchPhase { IDLE, SWITCHING, RESTORING }

    private int placeCooldown = 0;
    private int actionSettle = 0;
    private final Map<BlockPos, Long> failedTargets = new HashMap<>();

    private TorchPhase torchPhase = TorchPhase.IDLE;
    private int torchWait = 0;
    private int torchTimeout = 0;
    /** 切回时目标快捷栏槽位，-1 表示不需要 */
    private int torchPrevSlot = -1;
    /** 需要换回背包的槽位，-1 表示不需要 */
    private int torchSwapSlot = -1;

    @Getter
    @Setter
    private double radius = 4.0;

    @Getter
    @Setter
    private int placeIfLightLevelLessThan = 3;

    /** 亮度判定是否把天空光算进去（关闭后只看方块光） */
    @Getter
    @Setter
    private boolean countSkyLight = true;

    @Getter
    @Setter
    private boolean autoPlaceTorch;

    private final SymList<BlockItem> whiteList;

    private AutoPlaceLightSourceFunction() {
        super("auto_place_light_source", "自动放置光源");

        whiteList = new SymList<>(this.getId(), "auto_place_light_source_white_list");
        whiteList.withDefaultItems(createDefaultWhiteList());
        addOption(new IntOption("place_if_light_level_less_than", "亮度阈值",
                "低于该亮度值的方块将被放置（方块光与天空光取较大值，随昼夜变化）",
                this::getPlaceIfLightLevelLessThan, this::setPlaceIfLightLevelLessThan, 0, 15, 1));
        addOption(new BooleanOption("count_sky_light", "计入天空光",
                "开启时白天室外/被天空光照亮的地方不插",
                this::isCountSkyLight, this::setCountSkyLight, false));
        addOption(new BooleanOption("auto_place_torch", "自动插火把",
                "主手不是白名单光源时，自动从背包切出火把插上再切回原来的物品（火把需在白名单内）",
                this::isAutoPlaceTorch, this::setAutoPlaceTorch, false));
    }

    @Override
    protected String tooltip() {
        return Tooltip.create()
                .line("自动放置光源")
                .keyValueLine("放置半径", String.valueOf(radius))
                .keyValueLine("亮度阈值，低于该值则放置", String.valueOf(placeIfLightLevelLessThan))
                .keyValueLine("计入天空光", countSkyLight ? "是" : "否")
                .keyValueLine("自动插火把", autoPlaceTorch ? "是" : "否")
                .display(whiteList, item -> item.getBlock().getName().getString())
                .toString();
    }

    @Override
    protected void onTrigger(Minecraft client) {
        if (!ClientGuard.ready(client)) {
            return;
        }
        Level level = client.level;
        LocalPlayer player = client.player;

        if (client.gui.screen() != null || player.isUsingItem()) {
            return;
        }
        /*
         * 挖掘/攻击/正在放置时不打断玩家操作；
         * 同时阻止刚挖掉的方块光照还没同步而被误判成暗处
         */
        if (client.options.keyAttack.isDown() || client.options.keyUse.isDown()) {
            actionSettle = ACTION_SETTLE_TICKS;
            if (torchPhase != TorchPhase.IDLE) {
                restoreHand(client, player);
            }
            return;
        }
        if (actionSettle > 0) {
            actionSettle--;
            return;
        }
        // 自动化破坏之后要待等光照同步
        long sinceBreak = level.getGameTime() - DestroyUtils.getLastBreakGameTime();
        if (DestroyUtils.getLastBreakGameTime() != Long.MIN_VALUE
                && sinceBreak >= 0 && sinceBreak < ACTION_SETTLE_TICKS) {
            return;
        }

        // 切换/切回流程优先，避免和正常放置互相打断
        if (torchPhase != TorchPhase.IDLE) {
            tickAutoTorch(client, player, level);
            return;
        }

        if (placeCooldown > 0) {
            placeCooldown--;
            return;
        }

        ItemStack mainHand = player.getMainHandItem();
        BlockItem mainItem = mainHand.getItem() instanceof BlockItem blockItem ? blockItem : null;

        // 主手就是白名单内的光源：正常放置，自动插火把让位
        if (mainItem != null && whiteList.contains(mainItem)) {
            placeWithHand(client, player, level, mainItem);
            return;
        }

        // 主手不是白名单光源：按配置从背包切出火把插上再切回
        if (autoPlaceTorch) {
            tryStartAutoTorch(client, player, level);
        }
    }

    @Override
    public void onPlayerChanged(Minecraft client) {
        failedTargets.clear();
        placeCooldown = 0;
        actionSettle = 0;
        torchPhase = TorchPhase.IDLE;
        torchPrevSlot = -1;
        torchSwapSlot = -1;
        torchWait = 0;
        torchTimeout = 0;
    }

    @Override
    protected void onDisable() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            restoreHand(client, client.player);
        } else {
            torchPhase = TorchPhase.IDLE;
            torchPrevSlot = -1;
            torchSwapSlot = -1;
        }
    }

    private void placeWithHand(Minecraft client, LocalPlayer player, Level level, BlockItem item) {
        long now = level.getGameTime();
        failedTargets.values().removeIf(expireAt -> expireAt <= now);

        Candidate candidate = scanFirstCandidate(client, player, level, item);
        if (candidate == null) {
            return;
        }
        if (PlaceUtils.place(client, candidate.hit())) {
            placeCooldown = PLACE_INTERVAL_TICKS;
        } else {
            // 放不下的位置先拉黑一段时间，免得每 tick 都对着同一格空点
            failedTargets.put(candidate.pos(), now + FAILED_TARGET_TTL_TICKS);
        }
    }

    /**
     * @return 可以尝试放置的候选，排序：亮度最低、距离玩家最近
     */
    private Candidate scanFirstCandidate(Minecraft client, LocalPlayer player, Level level,
                                         BlockItem mainHandItem) {
        ScanUtils.ScanResult scanResult = ScanUtils.buildScanResult(radius);
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange();

        return ScanUtils.collectBlocksTargets(scanResult).stream()
                .filter(pos -> !failedTargets.containsKey(pos))
                .filter(pos -> lightAt(level, pos) < placeIfLightLevelLessThan)
                // 只用几何上说得通的面：检查的命中结果就是最后点击的那个
                .map(pos -> {
                    BlockHitResult hit = PlaceUtils.findPlaceHit(mainHandItem, client, pos, reach);
                    return hit == null ? null : new Candidate(pos, hit);
                })
                .filter(Objects::nonNull)
                .min(Comparator
                        .comparingInt((Candidate c) -> lightAt(level, c.pos()))
                        .thenComparingDouble(c -> c.pos().distToCenterSqr(eye)))
                .orElse(null);
    }

    /**
     * 该位置的亮度：计入天空光时取方块光与天空光的较大值（随昼夜变化），
     * 否则只看方块光。
     */
    private int lightAt(Level level, BlockPos pos) {
        return countSkyLight
                ? level.getMaxLocalRawBrightness(pos)
                : level.getBrightness(LightLayer.BLOCK, pos);
    }

    private record Candidate(BlockPos pos, BlockHitResult hit) {
    }

    /**
     *
     * 自动插火把
     * 开始一次"切出火把 → 插上 → 切回"的流程
     */
    private void tryStartAutoTorch(Minecraft client, LocalPlayer player, Level level) {
        BlockItem torch = torchBlockItem();
        if (torch == null) {
            return;
        }
        // 没有可插的位置就别折腾背包
        if (scanFirstCandidate(client, player, level, torch) == null) {
            return;
        }
        Inventory inv = player.getInventory();
        int hotbarSlot = findItemSlot(inv, Items.TORCH, Constants.HOTBAR_START, Constants.HOTBAR_END);
        if (hotbarSlot >= 0) {
            if (inv.getSelectedSlot() == hotbarSlot) {
                // 已经在手上，正常放置逻辑会处理
                return;
            }
            torchPrevSlot = inv.getSelectedSlot();
            torchSwapSlot = -1;
            PlaceUtils.selectHotbarSlot(client, hotbarSlot);
        } else {
            int invSlot = findItemSlot(inv, Items.TORCH, Constants.INV_START, Constants.INV_END);
            if (invSlot < 0) {
                return;
            }
            torchPrevSlot = -1;
            torchSwapSlot = invSlot;
            PlaceUtils.swapInventoryIntoSelectedHotbar(client, invSlot);
        }
        torchPhase = TorchPhase.SWITCHING;
        torchWait = TORCH_SWITCH_WAIT_TICKS;
        torchTimeout = TORCH_TIMEOUT_TICKS;
    }

    private void tickAutoTorch(Minecraft client, LocalPlayer player, Level level) {
        if (torchWait > 0) {
            torchWait--;
            return;
        }
        if (torchPhase == TorchPhase.SWITCHING) {
            BlockItem torch = torchBlockItem();
            if (torch == null) {
                restoreHand(client, player);
                return;
            }
            if (!player.getMainHandItem().is(torch)) {
                // 等服务器把手持物同步过来
                if (--torchTimeout > 0) {
                    torchWait = 1;
                } else {
                    restoreHand(client, player);
                }
                return;
            }
            Candidate candidate = scanFirstCandidate(client, player, level, torch);
            if (candidate != null && PlaceUtils.place(client, candidate.hit())) {
                placeCooldown = PLACE_INTERVAL_TICKS;
            }
            torchPhase = TorchPhase.RESTORING;
            torchWait = TORCH_SWITCH_WAIT_TICKS;
            return;
        }
        // RESTORING
        restoreHand(client, player);
    }

    /**
     * 切回原来的手持物
     */
    private void restoreHand(Minecraft client, LocalPlayer player) {
        if (player == null) {
            torchPhase = TorchPhase.IDLE;
            torchPrevSlot = -1;
            torchSwapSlot = -1;
            return;
        }
        if (torchSwapSlot >= 0) {
            PlaceUtils.swapInventoryIntoSelectedHotbar(client, torchSwapSlot);
        } else if (torchPrevSlot >= 0) {
            PlaceUtils.selectHotbarSlot(client, torchPrevSlot);
        }
        torchPhase = TorchPhase.IDLE;
        torchPrevSlot = -1;
        torchSwapSlot = -1;
        torchWait = 0;
        torchTimeout = 0;
        placeCooldown = TORCH_COOLDOWN_TICKS;
    }

    /**
     * 火把在白名单内才允许自动切出
     */
    private BlockItem torchBlockItem() {
        return Items.TORCH instanceof BlockItem torch && whiteList.contains(torch) ? torch : null;
    }

    private static int findItemSlot(Inventory inv, Item item, int from, int to) {
        for (int i = from; i < to; i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(item)) {
                return i;
            }
        }
        return -1;
    }

    private List<BlockItem> createDefaultWhiteList() {
        List<BlockItem> defaultItems = new ArrayList<>();
        addBlockItem(defaultItems, BlockItemIds.TORCH);
        addBlockItem(defaultItems, BlockItemIds.LANTERN);
        addBlockItem(defaultItems, BlockItemIds.SOUL_LANTERN);
        addBlockItem(defaultItems, BlockItemIds.END_ROD);
        BlockItemIds.COPPER_LANTERN.forEach(id -> addBlockItem(defaultItems, id));
        return defaultItems;
    }

    /**
     * BlockItemId 只存了注册名（ResourceKey）
     * 需要先在物品注册表里解析出真正的物品，再判断是不是 BlockItem
     */
    private static void addBlockItem(List<BlockItem> out, BlockItemId id) {
        if (BuiltInRegistries.ITEM.getValue(id.item()) instanceof BlockItem blockItem) {
            out.add(blockItem);
        }
    }
}
