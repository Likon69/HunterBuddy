package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;

final class HunterCrossRefusal {
    private static final double YAW_TO_HEADING = 90;

    private HunterCrossRefusal() {}

    static double headingOf(double yaw) { return Math.toRadians(yaw + YAW_TO_HEADING); }

    static void show(HunterRoute route, String server, String reason) {
        route.runtime().log("SELECTION_CROSS_REFUSED reason=" + reason);
        if (!route.lineRun().lineActive()) {
            double heading = headingOf(route.player().yaw());
            route.runtime().log("START_HEADING_AFTER_REFUSAL heading=" + Math.round(Math.toDegrees(heading)));
            route.branchControl().beginArrivalAcquisition(heading);
        }
        HunterMapOrders.refuse(server, "cross and follow selection: refused: " + reason);
    }
}
