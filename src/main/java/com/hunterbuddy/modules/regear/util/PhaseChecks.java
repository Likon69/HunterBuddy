package com.hunterbuddy.modules.regear.util;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

final class PhaseChecks {
    private PhaseChecks() {
    }

    static boolean isInsideBlocks() {
        AABB box = playerBox();
        if (box == null) return false;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
                if (isColumnSolid(cell, box, x, y)) return true;
            }
        }
        return false;
    }

    private static boolean isColumnSolid(BlockPos.MutableBlockPos cell, AABB box, int x, int y) {
        for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
            if (isSolid(cell.set(x, y, z))) return true;
        }
        return false;
    }

    static boolean isFeetAndHeadBlocked() {
        AABB box = playerBox();
        if (box == null) return false;
        int feetY = Mth.floor(box.minY);
        int headY = Mth.floor(box.maxY);
        boolean feetBlocked = false;
        boolean headBlocked = false;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                feetBlocked |= isSolid(cell.set(x, feetY, z));
                headBlocked |= isSolid(cell.set(x, headY, z));
            }
        }
        return feetBlocked && headBlocked;
    }

    private static AABB playerBox() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        return mc.player.getBoundingBox();
    }

    private static boolean isSolid(BlockPos cell) {
        Minecraft mc = Minecraft.getInstance();
        return !mc.level.getBlockState(cell).getCollisionShape(mc.level, cell).isEmpty();
    }
}
