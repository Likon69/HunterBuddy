package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterNotePlacedBlock;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterCrossingDropSite implements HunterDropSite {
    private final HunterCheckContext check;

    HunterCrossingDropSite(HunterCheckContext check) { this.check = check; }

    @Override
    public boolean dropColumnAllowed(Sensors sensors) {
        BlockPos drop = HunterDropPhysics.catchCell(sensors);
        HunterGrid grid = check.route().runtime().regions().grid(check.originDimension());
        return check.route().navigation().trailChunks().era(grid, check.originDimension(), drop.getX() >> 4, drop.getZ() >> 4).trail();
    }

    @Override
    public boolean cutReady(Sensors sensors) {
        boolean unsafeToCut = (check.reused().present() || !check.aim().chosen() || !sensors.gliding()
            || !HunterGroundBelow.cutForCrossing(check.route().world(), sensors, check.route().settings().integer("lava-anchor-margin")));
        if (unsafeToCut) return false;
        return withinCutDistance(sensors) && dropColumnAllowed(sensors) && HunterAirAnchorTree.noLavaBelow(check.route());
    }

    @Override
    public boolean crossing() { return true; }

    @Override
    public boolean existingSupport() { return false; }

    @Override
    public Node standOnExistingSupport() { return new Succeed(); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() {
        return key -> new Sequence("note-crossing-anchor", new HunterNotePlacedBlock(check, key), new HunterNoteStanding(check, key));
    }

    private boolean withinCutDistance(Sensors sensors) {
        BlockPos target = check.aim().target();
        return Math.hypot(target.getX() + 0.5 - sensors.x(), target.getZ() + 0.5 - sensors.z())
            <= check.route().settings().decimal("native-arrival-distance");
    }
}
