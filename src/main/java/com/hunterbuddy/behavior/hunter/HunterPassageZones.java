package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class HunterPassageZones {
    private List<HunterPassageZone> current = List.of();

    boolean refresh(HunterNavigation navigation, HunterDimension dimension, int radius, List<HunterCrossing> crossings, HunterGrid grid,
                    Consumer<String> log) {
        List<HunterPassageZone> next = around(dimension, radius, crossings, grid);
        if (grid != null) grid.passageZones = next;
        if (next.equals(current)) return false;
        current = next;
        navigation.passageZones(next, log);
        return true;
    }

    static List<HunterPassageZone> around(HunterDimension dimension, int radius, List<HunterCrossing> crossings, HunterGrid grid) {
        Set<HunterPassageZone> zones = new LinkedHashSet<>();
        for (HunterCrossing crossing : crossings) {
            if (crossing.from() == dimension) zones.add(zone(dimension, crossing.source(), radius));
            if (crossing.to() == dimension) zones.add(zone(dimension, crossing.destination(), radius));
        }
        if (grid != null) grid.portals.values().stream().filter(portal -> portal.source() == HunterPortal.Source.OWN)
            .sorted(Comparator.comparing(HunterPortal::id))
            .forEach(portal -> zones.add(new HunterPassageZone(dimension, (int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16), radius)));
        return List.copyOf(zones);
    }

    private static HunterPassageZone zone(HunterDimension dimension, HunterCheckPoint point, int radius) {
        return new HunterPassageZone(dimension, point.block().getX() >> 4, point.block().getZ() >> 4, radius);
    }
}
