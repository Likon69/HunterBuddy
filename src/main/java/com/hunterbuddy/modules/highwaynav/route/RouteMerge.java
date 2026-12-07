package com.hunterbuddy.modules.highwaynav.route;

import java.util.ArrayList;
import java.util.List;

final class RouteMerge {
    private RouteMerge() {}

    static List<Leg> collinear(List<Leg> legs) {
        if (legs.size() < 2) return new ArrayList<>(legs);
        List<Leg> merged = new ArrayList<>();
        Leg current = legs.get(0);
        for (int i = 1; i < legs.size(); i++) {
            Leg next = legs.get(i);
            if (current.highway().equals(next.highway()) && sameDirection(current, next)) {
                current = new Leg(current.from(), next.to(), current.highway(), current.distance() + next.distance());
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private static boolean sameDirection(Leg a, Leg b) {
        double ax = a.to().x() - a.from().x();
        double az = a.to().z() - a.from().z();
        double bx = b.to().x() - b.from().x();
        double bz = b.to().z() - b.from().z();
        return ax * bx + az * bz > 0;
    }
}
