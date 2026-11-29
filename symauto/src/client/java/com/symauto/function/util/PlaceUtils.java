package com.symauto.function.util;

import com.symauto.core.Constants;
import com.symbase.function.util.BlockInteractionUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Predicate;

/**
 * 放置相关的通用逻辑：命中面构造与校验、放置（含伪潜行）、临时切换手持物。
 */
public class PlaceUtils {
    private PlaceUtils() {
    }

    public static final Direction[] ALL_SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST,
            Direction.DOWN, Direction.UP
    };
    // 仅水平，为了适配半砖
    public static final Direction[] HORIZONTAL_SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };
    /**
     * 放置候选面顺序：先"下方支撑面"（点地板，落点朝上，火把/末地烛这类需要下方支撑），
     * 再水平侧面（挂墙），最后上方（吊灯）
     */
    private static final Direction[] PLACE_SIDE_ORDER = {
            Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP
    };

    /* ============================ 可放置性判断 ============================ */

    /**
     * 检查方块是否可放置
     */
    public static boolean canPlaceAt(BlockItem blockItem, BlockPos pos,
                                     LocalPlayer player, ClientLevel level) {
        return findPlaceHit(blockItem, Minecraft.getInstance(), pos,
                player.blockInteractionRange()) != null;
    }

    /**
     * 检查方块是否可放置
     * 与 BlockItem.getPlacementState 对齐：除了要有放置状态，还得有支撑能存活，
     * 否则会点空（例如按住空气格子放火把）
     */
    public static boolean canPlaceAt(BlockItem blockItem, BlockHitResult hit,
                                     LocalPlayer player, ClientLevel level) {
        return placementState(blockItem, hit, player, level) != null;
    }

    /**
     * 用目标方块自己的物品栈算出放置状态，判定与 BlockItem.getPlacementState 一致
     *
     * @return 放置状态；放不下时返回 null
     */
    private static BlockState placementState(BlockItem blockItem, BlockHitResult hit,
                                             LocalPlayer player, ClientLevel level) {
        if (blockItem == null || hit == null || player == null || level == null) {
            return null;
        }
        // 用目标方块自己的物品栈构造上下文，避免手上拿着别的方块时判定偏差
        BlockPlaceContext ctx = new BlockPlaceContext(
                level, player, InteractionHand.MAIN_HAND, new ItemStack(blockItem), hit);
        BlockState state = blockItem.getBlock().getStateForPlacement(ctx);
        return state != null && state.canSurvive(level, ctx.getClickedPos()) ? state : null;
    }

    /* ============================== 命中面构造 ============================== */

    /**
     * 完整方块：优先点相邻实心方块的面
     */
    public static BlockHitResult buildFullBlockHit(Minecraft client, BlockPos target, double reach) {
        if (client == null || client.level == null) {
            return null;
        }
        for (Direction dir : ALL_SIDES) {
            BlockHitResult hit = buildSideHit(client, target, dir, reach, null);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /**
     * 需要上半/下半的方块（半砖、活板门）：按 half 把点击高度贴到目标格的上部/下部，
     * 这样放下的是对应的上半或下半
     */
    public static BlockHitResult buildHalfHit(Minecraft client, BlockPos target, double reach, Half half) {
        if (client == null || client.level == null) {
            return null;
        }
        for (Direction dir : PLACE_SIDE_ORDER) {
            BlockHitResult hit = buildSideHit(client, target, dir, reach, half);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /**
     * 没有非交互支撑面时，直接点可替换方块自身
     */
    public static BlockHitResult buildSelfHit(Minecraft client, BlockPos target, double reach, Half half) {
        if (client == null || client.level == null || target == null) {
            return null;
        }
        BlockState state = client.level.getBlockState(target);
        if (!state.canBeReplaced()) {
            return null;
        }
        Vec3 hitPos = Vec3.atCenterOf(target);
        if (!withinReach(client, hitPos, reach)) {
            return null;
        }
        // 点目标格自身时，点击面决定上半/下半
        Direction face = half == Half.TOP ? Direction.DOWN : Direction.UP;
        return new BlockHitResult(hitPos, face, target, false);
    }

    /**
     * 优先点相邻实心方块的面，失败再点目标格自身
     */
    public static BlockHitResult buildPlaceHit(Minecraft client, BlockPos target, double reach, Half half) {
        BlockHitResult hit = half == null
                ? buildFullBlockHit(client, target, reach)
                : buildHalfHit(client, target, reach, half);
        if (hit != null) {
            return hit;
        }
        return buildSelfHit(client, target, reach, half);
    }

    /**
     * 找一条"真的放得下"的命中结果（不约束上下半）
     *
     * @param target 必须是可替换方块（空气/水/草等）
     * @return 可直接用于 useItemOn 的命中结果，放不下时返回 null
     */
    public static BlockHitResult findPlaceHit(BlockItem blockItem, Minecraft client, BlockPos target,
                                              double reach) {
        return findPlaceHit(blockItem, client, target, reach, null, null);
    }

    /**
     * 找一条"真的放得下"的命中结果，并可选校验放出来的方块状态。
     * 不先做这一步的话，buildPlaceHit 给出的第一个几何命中面可能并不被该方块接受
     * （例如火把只认朝上的面或贴墙，半砖/活板门还要求上半或下半），点了只会空放或放错。
     *
     * @param half   需要的上半/下半（半砖、活板门），null 表示不约束
     * @param accept 额外校验放置出来的方块状态，null 表示不校验
     * @return 可直接用于 useItemOn 的命中结果，放不下时返回 null
     */
    public static BlockHitResult findPlaceHit(BlockItem blockItem, Minecraft client, BlockPos target,
                                              double reach, Half half, Predicate<BlockState> accept) {
        if (client == null || client.level == null || client.player == null
                || blockItem == null || target == null) {
            return null;
        }
        ClientLevel level = client.level;
        if (!level.getBlockState(target).canBeReplaced()) {
            return null;
        }
        for (Direction dir : PLACE_SIDE_ORDER) {
            BlockHitResult hit = buildSideHit(client, target, dir, reach, half);
            if (hit != null && accepts(placementState(blockItem, hit, client.player, level), accept)) {
                return hit;
            }
        }
        BlockHitResult selfHit = buildSelfHit(client, target, reach, half);
        if (selfHit != null && accepts(placementState(blockItem, selfHit, client.player, level), accept)) {
            return selfHit;
        }
        return null;
    }

    private static boolean accepts(BlockState state, Predicate<BlockState> accept) {
        return state != null && (accept == null || accept.test(state));
    }

    private static BlockHitResult buildSideHit(Minecraft client, BlockPos target, Direction dir,
                                               double reach, Half half) {
        if (client == null || client.level == null || target == null) {
            return null;
        }
        BlockPos neighbor = target.relative(dir);
        BlockState ns = client.level.getBlockState(neighbor);
        if (ns.isAir() || ns.canBeReplaced()) {
            return null;
        }
        if (BlockInteractionUtils.isInteractiveBlock(ns.getBlock())) {
            return null;
        }
        VoxelShape shape = ns.getShape(client.level, neighbor);
        if (shape.isEmpty()) {
            return null;
        }
        double hy;
        if (half == null) {
            // 点上方方块点其下表面、点下方方块点其上表面，水平方向取形状中心
            hy = switch (dir) {
                case UP -> neighbor.getY() + shape.min(Direction.Axis.Y);
                case DOWN -> neighbor.getY() + shape.max(Direction.Axis.Y);
                default -> neighbor.getY() + (shape.min(Direction.Axis.Y) + shape.max(Direction.Axis.Y)) * 0.5;
            };
        } else if (dir.getAxis().isHorizontal()) {
            // 水平面：点击高度决定上半/下半（半砖、活板门都看这个）
            hy = neighbor.getY() + (half == Half.TOP ? 0.95 : 0.05);
        } else {
            // 垂直面：点下方方块的上表面就是下半，点上方方块的下表面就是上半
            hy = neighbor.getY() + (dir == Direction.UP
                    ? shape.min(Direction.Axis.Y) + 0.01
                    : Math.max(0.01, shape.max(Direction.Axis.Y) - 0.01));
        }
        Vec3 hitPos = new Vec3(
                neighbor.getX() + 0.5 - dir.getStepX() * 0.5,
                hy,
                neighbor.getZ() + 0.5 - dir.getStepZ() * 0.5
        );
        if (!withinReach(client, hitPos, reach)) {
            return null;
        }
        return new BlockHitResult(hitPos, dir.getOpposite(), neighbor, false);
    }

    /**
     * 无伪潜行的放置
     *
     * @return 是否真的放上去了；放不上去时不挥手
     */
    public static boolean place(Minecraft client, BlockHitResult hit) {
        return place(client, hit, false);
    }

    /**
     * 放置，可选伪潜行（避免打开容器界面）
     *
     * @return 是否真的放上去了；放不上去时不挥手
     */
    public static boolean place(Minecraft client, BlockHitResult hit, boolean fakeSneak) {
        if (client == null || client.player == null || client.gameMode == null || hit == null) {
            return false;
        }
        Input originalInput = client.player.input.keyPresses;
        boolean sneak = fakeSneak && !client.player.isShiftKeyDown();
        if (sneak) {
            Input sneakInput = withShift(originalInput, true);
            client.player.input.keyPresses = sneakInput;
            client.player.setShiftKeyDown(true);
            sendInput(client, sneakInput);
        }

        InteractionResult result;
        try {
            result = client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
        } finally {
            if (sneak) {
                client.player.input.keyPresses = originalInput;
                client.player.setShiftKeyDown(false);
                sendInput(client, originalInput);
            }
        }
        if (!result.consumesAction()) {
            return false;
        }
        client.player.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /**
     * 对指定命中执行一次"使用物品"（采摘、骨粉、种植等）
     */
    public static boolean useOn(Minecraft client, BlockHitResult hit, InteractionHand hand) {
        if (client == null || client.player == null || client.gameMode == null || hit == null) {
            return false;
        }
        InteractionResult result = client.gameMode.useItemOn(client.player, hand, hit);
        return result.consumesAction();
    }

    /**
     * 一步完成"找面 + 放置"
     */
    public static boolean placeAt(Minecraft client, BlockPos target, BlockItem item,
                                  Half half, boolean fakeSneak) {
        if (client == null || client.player == null || target == null || item == null) {
            return false;
        }
        BlockHitResult hit = findPlaceHit(item, client, target,
                client.player.blockInteractionRange(), half, null);
        return hit != null && place(client, hit, fakeSneak);
    }

    /**
     * 检查方块是否在放置范围内
     */
    public static boolean withinReach(Minecraft client, Vec3 point, double reach) {
        if (client == null || client.player == null) {
            return false;
        }
        return client.player.position().distanceToSqr(point) <= reach * reach;
    }

    /**
     * 根据当前站立高度推断应放上半还是下半（半砖、活板门通用）
     */
    public static Half desiredHalf(Minecraft client) {
        if (client == null || client.player == null) {
            return Half.BOTTOM;
        }
        double feetY = client.player.getY();
        double fraction = feetY - Math.floor(feetY);
        return fraction < 0.25 || fraction >= 0.75 ? Half.TOP : Half.BOTTOM;
    }

    /**
     * 根据当前站立高度推断应放上半砖还是下半砖
     */
    public static SlabType desiredSlab(Minecraft client) {
        return desiredHalf(client) == Half.TOP ? SlabType.TOP : SlabType.BOTTOM;
    }

    /**
     * 切到指定快捷栏槽位，发手持物同步包
     *
     * @return 是否真的发生了切换
     */
    public static boolean selectHotbarSlot(Minecraft client, int slot) {
        if (client == null || client.player == null) {
            return false;
        }
        if (slot < Constants.HOTBAR_START || slot >= Constants.HOTBAR_END) {
            return false;
        }
        Inventory inv = client.player.getInventory();
        if (inv.getSelectedSlot() == slot) {
            return false;
        }
        inv.setSelectedSlot(slot);
        if (client.getConnection() != null) {
            client.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
        }
        return true;
    }

    /**
     * 把背包里的某个格子与当前选中的快捷栏格子交换，发容器点击包
     * 再调用一次同样的参数即可换回来
     *
     * @return 是否发出了交换
     */
    public static boolean swapInventoryIntoSelectedHotbar(Minecraft client, int inventorySlot) {
        if (client == null || client.player == null || client.gameMode == null) {
            return false;
        }
        if (inventorySlot < Constants.INV_START || inventorySlot >= Constants.INV_END) {
            return false;
        }
        int selected = client.player.getInventory().getSelectedSlot();
        client.gameMode.handleContainerInput(
                client.player.inventoryMenu.containerId,
                inventorySlot,
                selected,
                ContainerInput.SWAP,
                client.player
        );
        return true;
    }

    private static Input withShift(Input input, boolean shift) {
        return new Input(
                input.forward(),
                input.backward(),
                input.left(),
                input.right(),
                input.jump(),
                shift,
                input.sprint()
        );
    }

    private static void sendInput(Minecraft client, Input input) {
        if (client.getConnection() != null) {
            client.getConnection().send(new ServerboundPlayerInputPacket(input));
        }
    }
}
