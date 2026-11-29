package com.symauto.function.util;

import com.google.common.collect.Lists;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class ScanUtils {
    private static final double DEFAULT_RADIUS = 4.0;

    public record ScanResult(
            Vec3 eye,
            int reachInt,
            double reachSq,
            double currentY,
            BlockPos centerPos,
            BlockHitResult hitResult
    ) {
    }

    private ScanUtils() {
    }

    public static ScanResult buildScanResult() {
        return buildScanResult(DEFAULT_RADIUS);
    }

    public static ScanResult buildScanResult(double radius) {
        LocalPlayer player = Minecraft.getInstance().player;
        double reachDouble = Math.min(radius, player.blockInteractionRange());
        BlockHitResult hitResult = crosshairHit(reachDouble);
        return new ScanResult(
                player.getEyePosition(),
                (int) Math.ceil(reachDouble),
                reachDouble * reachDouble,
                player.getY(),
                player.blockPosition(),
                hitResult
        );
    }

    /**
     * 准心射线命中的方块；超出扫描范围或不可破坏时返回 null
     */
    private static BlockHitResult crosshairHit(double reachSq) {
        Minecraft client = Minecraft.getInstance();
        if (!(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() == HitResult.Type.MISS) {
            return null;
        }
        BlockPos pos = hit.getBlockPos();
        if (pos.distToCenterSqr(client.player.getEyePosition()) > reachSq) {
            return null;
        }
        return hit;
    }

    public static List<BlockPos> collectBlocksTargets(ScanResult scanResult) {
        List<BlockPos> targets = Lists.newArrayList();
        int r = scanResult.reachInt();
        Vec3 eye = scanResult.eye();
        double reachSq = scanResult.reachSq();
        BlockPos center = scanResult.centerPos();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-r, -r, -r), center.offset(r, r, r))) {
            if (pos.distToCenterSqr(eye) > reachSq) {
                continue;
            }
            targets.add( pos.immutable());
        }

        targets.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(eye)));
        return targets;
    }

    public static List<BlockPos> collectBlocksTargets(ScanResult scanResult, Predicate<BlockPos> predicate) {
        List<BlockPos> targets = Lists.newArrayList();
        int r = scanResult.reachInt();
        Vec3 eye = scanResult.eye();
        double reachSq = scanResult.reachSq();
        BlockPos center = scanResult.centerPos();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-r, -r, -r), center.offset(r, r, r))) {
            if (pos.distToCenterSqr(eye) > reachSq) {
                continue;
            }
            if (!predicate.test(pos)) {
                continue;
            }
            targets.add( pos.immutable());
        }

        targets.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(eye)));
        return targets;
    }

    public static <T> List<T> filterTargets(List<T> targets, Predicate<T> predicate) {
        return targets.stream()
                .filter(predicate)
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
