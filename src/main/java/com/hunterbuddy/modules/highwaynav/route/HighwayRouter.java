package com.hunterbuddy.modules.highwaynav.route;

import com.hunterbuddy.modules.highwaynav.network.HighwayNetwork;
import com.hunterbuddy.modules.highwaynav.network.Vec2d;
import java.util.List;

public final class HighwayRouter {
    private static final double PLAYER_REACH = 150.0;

    private HighwayRouter() {}

    public static Plan compute(double playerX, double playerZ, double goalX, double goalZ) {
        Vec2d player = new Vec2d(playerX, playerZ);
        HighwaySnap.Snap start = HighwaySnap.nearest(playerX, playerZ);
        double reach = HighwayNetwork.dist(start.point(), player);
        if (reach > PLAYER_REACH) return Plan.refused(RouteRefusal.tooFar(start, reach, PLAYER_REACH));
        HighwaySnap.Snap end = HighwaySnap.nearest(goalX, goalZ);
        double goalOffset = HighwayNetwork.dist(end.point(), new Vec2d(goalX, goalZ));
        HighwaySearch search = HighwaySearch.run(player, start.highway(), start.point(), end.point(), end.highway());
        Route graphRoute = search.route();
        double directCost = start.highway().equals(end.highway()) ? HighwayNetwork.dist(player, end.point()) : Double.MAX_VALUE;
        if (directCost <= HighwaySearch.END_REACH) return Plan.of(Route.empty(), goalOffset);
        if (directCost <= search.total() && directCost < Double.MAX_VALUE) {
            return Plan.of(Route.of(List.of(new Leg(player, end.point(), start.highway(), directCost))), goalOffset);
        }
        return graphRoute == null ? Plan.refused(RouteRefusal.noRoute(goalX, goalZ)) : Plan.of(graphRoute, goalOffset);
    }
}
