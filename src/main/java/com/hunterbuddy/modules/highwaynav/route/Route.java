package com.hunterbuddy.modules.highwaynav.route;

import com.hunterbuddy.modules.highwaynav.network.Vec2d;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record Route(List<Leg> legs, double totalDistance, List<Vec2d> waypoints) {
    public static Route of(List<Leg> raw) {
        List<Leg> legs = Collections.unmodifiableList(RouteMerge.collinear(raw));
        List<Vec2d> waypoints = new ArrayList<>();
        if (!legs.isEmpty()) waypoints.add(legs.get(0).from());
        for (Leg leg : legs) waypoints.add(leg.to());
        return new Route(legs, legs.stream().mapToDouble(Leg::distance).sum(), Collections.unmodifiableList(waypoints));
    }

    public static Route empty() {
        return of(List.of());
    }

    public String summary() {
        return String.format("%.0f blocks across %d leg%s", totalDistance, legs.size(), legs.size() == 1 ? "" : "s");
    }
}
