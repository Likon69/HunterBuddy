package com.hunterbuddy.mcp.actions;

import java.util.function.Function;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class McpBlockAim {
    private McpBlockAim() {}
    public static <T> T interact(HitResult ray, BlockPos target, Direction face, Vec3d eye, double reach, Function<BlockHitResult, T> action) {
        if (!(ray instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target)
            || hit.getSide() != face || eye.distanceTo(hit.getPos()) > reach) throw new IllegalArgumentException("not aimed at target block");
        return action.apply(hit);
    }
}
