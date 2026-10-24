package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

final class HunterPassageZones {
    private static final int CORRIDOR_RADIUS = 1;
    private final Map<String, List<HunterPassageZone>> corridors = new LinkedHashMap<>();
    private List<HunterPassageZone> current = List.of();

    boolean refresh(HunterNavigation navigation, HunterDimension dimension, int radius, List<HunterCrossing> crossings, HunterGrid grid,
                    Consumer<String> log) {
        List<HunterPassageZone> next = withCorridors(around(dimension, radius, crossings, grid));
        if (grid != null) grid.passageZones = next;
        if (next.equals(current)) return false;
        current = next;
        navigation.passageZones(next, log);
        return true;
    }

    boolean open(HunterNode portal, HunterNavigation navigation, HunterGrid grid, int reach) {
        String key = portal.dimension + ":" + portal.id;
        if (corridors.containsKey(key)) return false;
        Long trail = nearestTrail(navigation, grid, portal, reach);
        corridors.put(key, trail == null ? List.of(new HunterPassageZone(portal.dimension, portal.chunkX, portal.chunkZ, CORRIDOR_RADIUS)) : corridor(portal, trail));
        return true;
    }

    boolean opened(HunterNode portal) { return corridors.containsKey(portal.dimension + ":" + portal.id); }

    private static List<HunterPassageZone> corridor(HunterNode portal, long trailCell) {
        int fromX = HunterCell.x(trailCell);
        int fromZ = HunterCell.z(trailCell);
        int steps = Math.max(1, (int) Math.ceil(Math.hypot(portal.chunkX - fromX, portal.chunkZ - fromZ)));
        List<HunterPassageZone> zones = new ArrayList<>();
        for (int step = 0; step <= steps; step++) {
            int x = (int) Math.round(fromX + (portal.chunkX - fromX) * (double) step / steps);
            int z = (int) Math.round(fromZ + (portal.chunkZ - fromZ) * (double) step / steps);
            zones.add(new HunterPassageZone(portal.dimension, x, z, CORRIDOR_RADIUS));
        }
        return zones;
    }

    private static Long nearestTrail(HunterNavigation navigation, HunterGrid grid, HunterNode portal, int reach) {
        Long best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > reach || distance >= bestDistance) continue;
            if (!navigation.era(grid, portal.dimension, portal.chunkX + dx, portal.chunkZ + dz).trail()) continue;
            best = HunterCell.key(portal.chunkX + dx, portal.chunkZ + dz);
            bestDistance = distance;
        }
        return best;
    }

    private List<HunterPassageZone> withCorridors(List<HunterPassageZone> base) {
        Set<HunterPassageZone> zones = new LinkedHashSet<>(base);
        corridors.values().forEach(zones::addAll);
        return List.copyOf(zones);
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
