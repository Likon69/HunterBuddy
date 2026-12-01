package com.hunterbuddy.behavior.hunter.route.relocation;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterUserOrder {
    private static final int BLOCKS_PER_CELL = 16;
    private static final int CELL_CENTER = 8;

    private HunterUserOrder() {}

    public static boolean pending(HunterRoute route) {
        return HunterMapOrders.crossingOrderPending(route.runtime().world().server()) || route.selection().active() || route.pilot().directOrderActive() || crossingOrdered(route);
    }

    private static boolean crossingOrdered(HunterRoute route) {
        HunterCheckContext check = route.crossingRun().skip();
        return check != null && check.skipNode() != null && route.pilot().crossingOrdered(check.skipNode());
    }

    public static double[] target(HunterRoute route) {
        if (route.pilot().directOrderActive()) {
            long cell = route.pilot().directOrderCell();
            return new double[] {HunterCell.x(cell) * BLOCKS_PER_CELL + CELL_CENTER, HunterCell.z(cell) * BLOCKS_PER_CELL + CELL_CENTER};
        }
        HunterCheckContext check = route.crossingRun().skip();
        HunterNode node = check == null ? null : check.skipNode();
        return node != null && node.dimension() == route.session().dimension() ? new double[] {node.x(), node.z()} : null;
    }
}
