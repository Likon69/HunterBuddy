package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.Direction;

public enum HunterArrivalPortalKind {
    SHAPE, DROWNED;
    static final double ARRIVAL_RADIUS_BLOCKS = 8;
    private static final int HUNTER_FRAME_CORNERS = 0;

    public static HunterArrivalPortalKind of(HunterRoute route) {
        HunterCrossing crossing = arrivalCrossingInReach(route);
        if (crossing == null) return null;
        HunterPortalShape shape = HunterPortalShape.nearby(route.world(), route.world().feet());
        if (shape == null) return null;
        return classify(shape.corners(), waterBeside(route, shape));
    }

    public static boolean present(HunterRoute route) { return portalInReach(route) != null; }

    static HunterPortalShape portalInReach(HunterRoute route) {
        HunterCrossing crossing = arrivalCrossingInReach(route);
        return crossing == null ? null : HunterPortalShape.nearby(route.world(), crossing.destination().block());
    }

    private static HunterCrossing arrivalCrossingInReach(HunterRoute route) {
        HunterCrossing crossing = route.passageZones().openCrossing();
        if (!arrivesHere(route.session().dimension(), crossing) || !route.world().loadedRadiusOne()) return null;
        boolean near = Math.hypot(route.player().x() - crossing.destination().x(), route.player().z() - crossing.destination().z()) <= ARRIVAL_RADIUS_BLOCKS;
        return near ? crossing : null;
    }

    static boolean arrivesHere(HunterDimension dimension, HunterCrossing crossing) {
        return dimension == HunterDimension.OVERWORLD && crossing != null && crossing.from() == HunterDimension.NETHER;
    }

    public static boolean returnDue(HunterRoute route) {
        return route.crossingRun().crossingNotSelected() && !route.crossingRun().crossingHold().held() && !route.lineRun().held() && of(route) == SHAPE;
    }

    private static boolean waterBeside(HunterRoute route, HunterPortalShape shape) {
        if (!shape.contains(route.world().feet())) return false;
        Direction normal = shape.along().rotateYClockwise();
        for (Direction side : new Direction[] {normal, normal.getOpposite()}) for (int column = 0; column < shape.width(); column++) {
            var cell = shape.base().offset(side).offset(shape.along(), column);
            if (route.world().loaded(cell) && route.world().state(cell).getFluidState().isIn(FluidTags.WATER)) return true;
        }
        return false;
    }

    static HunterArrivalPortalKind classify(int corners, boolean drowned) { return drowned ? DROWNED : corners == HUNTER_FRAME_CORNERS ? SHAPE : null; }
}
