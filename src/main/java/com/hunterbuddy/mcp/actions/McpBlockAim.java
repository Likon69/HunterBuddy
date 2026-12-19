package com.hunterbuddy.mcp.actions;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class McpBlockAim {
    private McpBlockAim() {}
    public static <T> T interact(HitResult ray, BlockPos target, Direction face, Vec3 eye, double reach, Function<BlockHitResult, T> action) {
        if (!(ray instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target)
            || hit.getDirection() != face || eye.distanceTo(hit.getLocation()) > reach) throw new IllegalArgumentException("not aimed at target block");
        return action.apply(hit);
    }
}
