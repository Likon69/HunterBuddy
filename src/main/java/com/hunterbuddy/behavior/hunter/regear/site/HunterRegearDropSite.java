package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAwaitDropSupport;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterRescuedCut;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterAirborneDanger;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

public final class HunterRegearDropSite implements HunterDropSite {
    private final HunterRoute route;

    public HunterRegearDropSite(HunterRoute route) { this.route = route; }

    @Override
    public boolean dropColumnAllowed(Sensors sensors) {
        if (route.session().area() == null) return true;
        BlockPos feet = HunterDropPhysics.Motion.of(sensors).feet();
        if (!route.navigation().areaTargets().regear(feet) || !anchorAllowed(HunterDropPhysics.catchCell(sensors))) return false;
        return anchorAllowed(HunterGroundBelow.predictedDrop(sensors, HunterGroundBelow.scan(route.world(), feet)).cell());
    }

    @Override
    public boolean anchorAllowed(BlockPos point) { return route.navigation().areaTargets().platform(point); }

    @Override
    public boolean cutReady(Sensors sensors) {
        return sensors.gliding() && dropColumnAllowed(sensors) && HunterGroundBelow.cutForRegear(route.world(), sensors, route.settings().integer("lava-anchor-margin"))
            && HunterAirAnchorTree.noLavaBelow(route) && HunterRescuedCut.allowed(route.regear().drop().rescues(HunterDropFlight.NEED), sensors, HunterAirborneDanger.groundDistance(route.world(), sensors));
    }

    @Override
    public boolean existingSupport() { return false; }

    @Override
    public Node standOnExistingSupport() { return new Succeed(); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() {
        return key -> new Sequence("record-regear-anchor", new HunterNoteDropAnchor(route, key), new HunterAwaitDropSupport(key), new HunterNoteBoxBlock(route, key));
    }
}
