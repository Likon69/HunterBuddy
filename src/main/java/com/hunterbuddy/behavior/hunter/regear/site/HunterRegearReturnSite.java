package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAnchorSupport;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

final class HunterRegearReturnSite implements HunterDropSite {
    private final HunterRoute route;
    private final HunterRegearDropSite anchorNotes;

    HunterRegearReturnSite(HunterRoute route) {
        this.route = route;
        anchorNotes = new HunterRegearDropSite(route);
    }

    @Override
    public boolean dropColumnAllowed(Sensors sensors) {
        if (route.session().area() == null) return true;
        if (!route.navigation().areaTargets().regear(route.regear().site())) return false;
        if (!route.regear().box().known()) return anchorNotes.dropColumnAllowed(sensors);
        return route.navigation().areaTargets().regear(HunterDropPhysics.Motion.of(sensors).feet());
    }

    @Override
    public boolean anchorAllowed(BlockPos point) {
        return route.regear().box().known() ? route.navigation().areaTargets().regear(point) : anchorNotes.anchorAllowed(point);
    }

    @Override
    public boolean cutReady(Sensors sensors) {
        if (!sensors.gliding() || !dropColumnAllowed(sensors) || !HunterGroundBelow.cutForRegear(route.world(), sensors, route.settings().integer("lava-anchor-margin"))) return false;
        if (!route.regear().box().known()) return withinCutDistance(sensors);
        return fallsOntoFloor(HunterDropPhysics.Motion.of(sensors));
    }

    @Override
    public boolean existingSupport() {
        HunterDropPhysics.Motion cut = route.regear().drop().cut();
        return route.regear().box().known() && cut != null && fallsOntoFloor(cut);
    }

    @Override
    public Node standOnExistingSupport() { return new HunterAwaitBoxFloor(route); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() { return anchorNotes.noteAnchor(); }

    private boolean fallsOntoFloor(HunterDropPhysics.Motion initial) {
        return route.regear().box().floor().stream().anyMatch(floor -> landsOn(initial, floor));
    }

    private boolean landsOn(HunterDropPhysics.Motion initial, BlockPos floor) {
        BlockPos cell = HunterDropPhysics.landing(initial, floor.getY(), pos -> HunterPortalSite.air(route.world(), pos));
        if (cell == null || cell.getX() != floor.getX() || cell.getZ() != floor.getZ()) return false;
        int drop = initial.feet().getY() - floor.getY() - 1;
        return route.navigation().areaTargets().regear(floor) && drop >= 0 && drop <= route.settings().integer("regear-return-max-drop")
            && HunterAnchorSupport.solidStand(route.world(), floor.up());
    }

    private boolean withinCutDistance(Sensors sensors) {
        BlockPos site = route.regear().site();
        return Math.hypot(site.getX() + 0.5 - sensors.x(), site.getZ() + 0.5 - sensors.z()) <= HunterAirApproach.AIR_DISTANCE;
    }
}
