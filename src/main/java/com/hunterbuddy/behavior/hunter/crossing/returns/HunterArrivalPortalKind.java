package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterArrivalPortalKind {
    private static final double ARRIVAL_RADIUS_BLOCKS = 8;
    private static final int FRAME_CORNERS = 4;

    private HunterArrivalPortalKind() {}

    public static String hunterReason(HunterRoute route) {
        if (route.session().dimension() != HunterDimension.OVERWORLD || !route.world().loadedRadiusOne()) return null;
        HunterCrossing crossing = route.passageZones().openCrossing();
        if (crossing == null || crossing.from() != HunterDimension.NETHER || crossing.returnAttempts() > 0) return null;
        if (Math.hypot(route.player().x() - crossing.destination().x(), route.player().z() - crossing.destination().z()) > ARRIVAL_RADIUS_BLOCKS) return null;
        HunterPortalShape shape = HunterPortalShape.nearby(route.world(), route.world().feet());
        if (shape == null) return null;
        if (HunterPortalGeometry.floating(route.world(), shape)) return "floating";
        return shape.corners() < FRAME_CORNERS ? "shape" : null;
    }
}
