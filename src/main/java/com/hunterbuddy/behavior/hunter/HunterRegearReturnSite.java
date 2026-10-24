package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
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
    public boolean dropColumnAllowed(Sensors sensors) { return true; }

    @Override
    public boolean cutReady(Sensors sensors) {
        if (!sensors.gliding() || !HunterGroundBelow.safeToCut(route.world, sensors, route.settings.integer("lava-anchor-margin"))) return false;
        if (!route.regear.box.known()) return withinCutDistance(sensors);
        return fallsOntoFloor(HunterDropPhysics.predict(route.world, sensors));
    }

    @Override
    public boolean existingSupport() {
        HunterDropPhysics.Prediction prediction = route.regear.drop.prediction;
        return route.regear.box.known() && prediction != null && fallsOntoFloor(prediction);
    }

    @Override
    public Node standOnExistingSupport() { return new HunterAwaitBoxFloor(route); }

    @Override
    public Function<Key<BlockPos>, Node> noteAnchor() { return anchorNotes.noteAnchor(); }

    private boolean fallsOntoFloor(HunterDropPhysics.Prediction prediction) {
        BlockPos cell = prediction.cell();
        BlockPos floor = route.regear.box.floor().stream()
            .filter(candidate -> candidate.getX() == cell.getX() && candidate.getZ() == cell.getZ()).findFirst().orElse(null);
        if (floor == null) return false;
        int drop = cell.getY() - floor.getY();
        return drop >= 0 && drop <= route.settings.integer("regear-return-max-drop")
            && HunterAnchorSupport.solidStand(route.world, floor.up()) && shaftClear(floor, drop);
    }

    private boolean shaftClear(BlockPos floor, int drop) {
        for (int height = 1; height <= drop + 1; height++) {
            if (!HunterPortalSite.air(route.world, floor.up(height))) return false;
        }
        return true;
    }

    private boolean withinCutDistance(Sensors sensors) {
        BlockPos site = route.regear.site();
        return Math.hypot(site.getX() + 0.5 - sensors.x(), site.getZ() + 0.5 - sensors.z()) <= HunterAirApproach.AIR_DISTANCE;
    }
}
