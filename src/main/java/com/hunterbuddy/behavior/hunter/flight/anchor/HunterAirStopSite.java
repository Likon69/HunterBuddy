package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterAirStopSite implements HunterDropSite {
    private final HunterRoute route;
    private final Supplier<BlockPos> point;

    public HunterAirStopSite(HunterRoute route, Supplier<BlockPos> point) {
        this.route = route;
        this.point = point;
    }

    @Override
    public boolean dropColumnAllowed(Sensors sensors) { return true; }

    @Override
    public boolean cutReady(Sensors sensors) {
        BlockPos target = point.get();
        return sensors.gliding() && HunterGroundBelow.cutForRegear(route.world(), sensors, route.settings().integer("lava-anchor-margin"))
            && Math.hypot(target.getX() + 0.5 - sensors.x(), target.getZ() + 0.5 - sensors.z()) <= HunterAirApproach.AIR_DISTANCE;
    }

    @Override
    public boolean existingSupport() { return false; }

    @Override
    public Node standOnExistingSupport() { return new Succeed(); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() { return key -> new Succeed(); }
}
