package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;

public final class HunterCrossingDiag {
    private HunterCrossingDiag() {}

    public static String line(String reason, BlockPos target, BlockPos player, int examined, int dry, String under, String bot) {
        String where = target == null ? "none" : (target.getX() - player.getX()) + "," + (target.getY() - player.getY()) + "," + (target.getZ() - player.getZ());
        return "reason=" + reason + " target=" + where + " trailCells=" + examined + " cuttable=" + dry + " under=" + under + " bot=" + bot;
    }

    public static String cut(String reason, BlockPos target, BlockPos player, String figures, String bot) {
        return "reason=" + reason + " target=" + (target.getX() - player.getX()) + "," + (target.getY() - player.getY()) + ","
            + (target.getZ() - player.getZ()) + " " + figures + " bot=" + bot;
    }

    public static String bot(Sensors sensors) {
        return String.format(Locale.ROOT, "gliding=%s y=%d speed=%.2f vy=%.2f", sensors.gliding(), sensors.feetY(),
            Math.hypot(sensors.velocityX(), sensors.velocityZ()), sensors.velocityY());
    }

    public static String refusal(WorldReader world, BlockPos point) {
        if (point == null) return "no untried trail cell for the crossing target";
        return refusalOf(HunterGroundBelow.scan(world, point));
    }

    public static final String OUT_OF_VIEW = "crossing target out of view and unloaded, it cannot load from here";

    static String refusalOf(HunterGroundBelow.Floor floor) {
        if (floor == null) return "crossing target over void or unloaded ground";
        if (floor.lava()) return "crossing target above lava";
        if (!floor.solid()) return "crossing target above water";
        return "no untried trail cell where the cut is allowed";
    }

    public static String under(WorldReader world, BlockPos point) {
        for (int y = point.getY() - 1; y >= world.bottomY(); y--) {
            BlockPos probe = new BlockPos(point.getX(), y, point.getZ());
            int drop = point.getY() - y;
            if (!world.inBounds(probe) || !world.loaded(probe)) return "nothing found unloaded depth=" + drop;
            var state = world.state(probe);
            String block = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if (!state.getFluidState().isEmpty()) return (state.is(Blocks.LAVA) || state.getFluidState().is(FluidTags.LAVA) ? "lava " : "fluid ") + block + " first=" + drop;
            if (!state.canBeReplaced()) return "solid " + block + " first=" + drop;
        }
        return "nothing found depth=" + (point.getY() - world.bottomY());
    }
}
