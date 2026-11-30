package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.modules.mine.BreakMath;
import com.hunterbuddy.util.Rockets;
import net.minecraft.util.math.BlockPos;

final class HunterAscentCheck {
    private static final double JUMP_HEIGHT_BLOCKS = 1.25;
    private static final double BODY_HEIGHT_BLOCKS = 1.8;
    static final int HEADROOM_CELLS = (int) Math.ceil(JUMP_HEIGHT_BLOCKS + BODY_HEIGHT_BLOCKS);
    static final int PIN_WINDOW_TICKS = 90;
    static final int PICKAXE_STONE_BREAK_TICKS = 20;
    static final int ROCKET_MARGIN = 2;
    static final int BREAK_LIMIT_TICKS = 300;
    private static final int BLOCKS_PER_BOOST_TICK = 1;

    private HunterAscentCheck() {}

    static int breakBudgetTicks(WorldReader world, BlockPos pos) {
        var player = world.client().player;
        float delta = BreakMath.delta(player, world.state(pos), world.client().world, pos);
        return (delta <= 0 ? 0 : (int) Math.ceil(1.0 / delta)) + BREAK_LIMIT_TICKS;
    }

    static int rocketsNeeded(HunterAscentColumn.Reading column, int ticksPerBlock, int handoffBlocks, int pushTicks) {
        int ticks = column.solidBlocks() * ticksPerBlock + (column.airBlocks() + handoffBlocks) / BLOCKS_PER_BOOST_TICK;
        return Math.ceilDiv(ticks, Math.max(1, pushTicks)) + ROCKET_MARGIN;
    }

    static String refusal(HunterRoute route, Sensors sensors, HunterAscentColumn.Reading column, int handoffBlocks) {
        String unusable = unusable(route.world(), sensors);
        if (unusable != null) return unusable;
        if (!sensors.onGround() && !sensors.inWater() && !sensors.submerged()) return "not-on-ground";
        return columnRefusal(route, sensors, column, handoffBlocks);
    }

    private static String unusable(WorldReader world, Sensors sensors) {
        if (!world.available()) return "world-unavailable";
        return sensors.inLava() ? "in-lava" : null;
    }

    static String columnRefusal(HunterRoute route, Sensors sensors, HunterAscentColumn.Reading column, int handoffBlocks) {
        WorldReader world = route.world();
        Outputs outputs = route.outputs();
        String unusable = unusable(world, sensors);
        if (unusable != null) return unusable;
        if (!world.elytraEquipped()) return "no-elytra";
        if (column.skyBlocks() == HunterAscentColumn.UNKNOWN_BLOCKS) return "column-unloaded";
        if (column.lava()) return "lava-in-column";
        int needed = rocketsNeeded(column, PICKAXE_STONE_BREAK_TICKS, handoffBlocks, HunterRocketPush.expectedTicks(HunterRocketPush.duration(world)));
        int have = world.countMatching(Rockets::isPlain);
        if (have < needed || !outputs.flight().rocketAvailable()) return "rockets have=" + have + " needed=" + needed;
        if (column.clear()) return null;
        String refusal = outputs.mining().refusal();
        return refusal != null ? refusal : HunterAscentColumn.protectedAbove(world, outputs);
    }
}
