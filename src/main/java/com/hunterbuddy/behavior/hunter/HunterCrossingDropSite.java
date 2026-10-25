package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterCrossingDropSite implements HunterDropSite {
    private final HunterCheckContext check;

    HunterCrossingDropSite(HunterCheckContext check) { this.check = check; }

    @Override
    public boolean dropColumnAllowed(Sensors sensors) {
        BlockPos drop = HunterDropPhysics.catchCell(sensors);
        HunterGrid grid = check.route.runtime.regions().grid(check.originDimension);
        if (check.reused.present()) return check.route.trailAllowed(grid, drop.getX() >> 4, drop.getZ() >> 4);
        return check.route.navigation.trailChunks().era(grid, check.originDimension, drop.getX() >> 4, drop.getZ() >> 4).trail();
    }

    @Override
    public boolean cutReady(Sensors sensors) {
        if (!check.aim.chosen() || !sensors.gliding() || !HunterGroundBelow.safeToCut(check.route.world, sensors, check.route.settings.integer("lava-anchor-margin"))) return false;
        return (!check.reused.present() || check.reused.shape() != null) && withinCutDistance(sensors);
    }

    @Override
    public boolean existingSupport() { return false; }

    @Override
    public Node standOnExistingSupport() { return new Succeed(); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() {
        return key -> new Sequence("note-crossing-anchor", new HunterNotePlacedBlock(check, key), new HunterNoteStanding(check, key));
    }

    private boolean withinCutDistance(Sensors sensors) {
        BlockPos target = check.aim.target();
        return Math.hypot(target.getX() + 0.5 - sensors.x(), target.getZ() + 0.5 - sensors.z()) <= HunterAirApproach.AIR_DISTANCE;
    }
}
