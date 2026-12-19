package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterCavity;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;

final class HunterCrawlHead {
    private final FlightPlan plan;
    private final Consumer<String> log;
    private final HunterTakeoffOwner takeoff;
    private BlockPos tried;
    private BlockPos head;

    HunterCrawlHead(FlightPlan plan, Consumer<String> log, HunterTakeoffOwner takeoff) {
        this.plan = plan;
        this.log = log;
        this.takeoff = takeoff;
    }

    boolean due(Sensors sensors) {
        if (sensors.gliding()) {
            tried = null;
            return false;
        }
        if (!sensors.onGround() || sensors.inWater() || sensors.submerged() || !plan.world().available()
            || takeoff.mode() == HunterTakeoffMode.IN_PLACE) return false;
        WorldReader world = plan.world();
        BlockPos feet = world.feet();
        BlockPos above = feet.above();
        if (above.equals(tried) || !world.inBounds(above) || !world.loaded(above) || world.state(feet).is(Blocks.NETHER_PORTAL)
            || HunterCavity.freeAbove(world, feet, 1) > 0) return false;
        String refusal = refusal(world, above);
        if (refusal != null) {
            tried = above;
            log.accept("TAKEOFF_HEAD_KEPT reason=" + refusal);
            return false;
        }
        head = above;
        return true;
    }

    BlockPos claim() {
        tried = head;
        return head;
    }

    void noteCleared() {
        log.accept("TAKEOFF_HEAD_CLEARED");
    }

    private String refusal(WorldReader world, BlockPos point) {
        if (MineGeometry.lavaAdjacent(world, point)) return "lava";
        for (Direction side : Direction.values()) {
            if (world.state(point.relative(side)).getBlock() instanceof BaseFireBlock) return "fire";
        }
        if (world.hardness(point) < 0 || plan.outputs().mining().protectedBlock(point)
            || world.client().level.getBlockEntity(point) != null) return "protected";
        return null;
    }
}
