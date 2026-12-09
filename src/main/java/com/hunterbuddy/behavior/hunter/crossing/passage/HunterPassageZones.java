package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailChunks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;


public final class HunterPassageZones {
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterRouteRuntime runtime;

    private final List<HunterCrossing> crossings = new ArrayList<>();
    private String endedCrossing;


    private static final int CORRIDOR_RADIUS = 1;
    private final Map<String, List<HunterPassageZone>> corridors = new LinkedHashMap<>();
    private List<HunterPassageZone> current = List.of();

    public boolean refresh(HunterDimension dimension, int radius, List<HunterCrossing> crossings, HunterGrid grid,
                    Consumer<String> log) {
        List<HunterPassageZone> next = withCorridors(around(dimension, radius, crossings, grid));
        if (grid != null) grid.publishPassageZones(next);
        if (next.equals(current)) return false;
        current = next;
        navigation.passageZones(next, log);
        return true;
    }

    public boolean open(HunterNode portal, HunterGrid grid, int reach) {
        String key = portal.dimension() + ":" + portal.id();
        if (corridors.containsKey(key)) return false;
        Long trail = nearestTrail(navigation, grid, portal, reach);
        corridors.put(key, trail == null ? List.of(new HunterPassageZone(portal.dimension(), portal.chunkX(), portal.chunkZ(), CORRIDOR_RADIUS)) : corridor(portal, trail));
        return true;
    }

    public boolean opened(HunterNode portal) { return corridors.containsKey(portal.dimension() + ":" + portal.id()); }

    private static List<HunterPassageZone> corridor(HunterNode portal, long trailCell) {
        int fromX = HunterCell.x(trailCell);
        int fromZ = HunterCell.z(trailCell);
        int steps = Math.max(1, (int) Math.ceil(Math.hypot(portal.chunkX() - fromX, portal.chunkZ() - fromZ)));
        List<HunterPassageZone> zones = new ArrayList<>();
        for (int step = 0; step <= steps; step++) {
            int x = (int) Math.round(fromX + (portal.chunkX() - fromX) * (double) step / steps);
            int z = (int) Math.round(fromZ + (portal.chunkZ() - fromZ) * (double) step / steps);
            zones.add(new HunterPassageZone(portal.dimension(), x, z, CORRIDOR_RADIUS));
        }
        return zones;
    }

    private static Long nearestTrail(HunterNavigation navigation, HunterGrid grid, HunterNode portal, int reach) {
        Long best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > reach || distance >= bestDistance) continue;
            if (!navigation.era(grid, portal.dimension(), portal.chunkX() + dx, portal.chunkZ() + dz).trail()) continue;
            best = HunterCell.key(portal.chunkX() + dx, portal.chunkZ() + dz);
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
        if (grid != null) grid.portals().values().stream().filter(portal -> portal.treatedAsOwn())
            .sorted(Comparator.comparing(HunterPortal::id))
            .forEach(portal -> zones.add(new HunterPassageZone(dimension, (int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16), radius)));
        return List.copyOf(zones);
    }

    private static HunterPassageZone zone(HunterDimension dimension, HunterCheckPoint point, int radius) {
        return new HunterPassageZone(dimension, point.block().getX() >> 4, point.block().getZ() >> 4, radius);
    }

    public void openPortalCorridor(HunterNode node) {
        if (node.square() != HunterNode.Square.SEEN_PORTAL) return;
        if (open(node, runtime.regions().grid(), navigation.vd() + HunterTrailChunks.ALLOWED_REACH)) {
            var grid = runtime.regions().grid(node.dimension());
            HunterPortal seen = grid == null || node.portalFrame() == null ? null : grid.portals().get(node.portalFrame());
            runtime.log("OFF_TRAIL_EXCEPTION_ENTERED reason=SEEN_PORTAL portal=" + node.id() + " dim=" + node.dimension() + " chunk=" + node.chunkX()
                + "," + node.chunkZ() + " source=" + (seen == null ? "unknown" : seen.source()) + " ageMs=" + (seen == null ? -1 : System.currentTimeMillis() - seen.seenAt())
                + " pair=" + (seen == null ? null : seen.pair()));
        }
    }

    public void closePortalCorridor(HunterNode node, String result) {
        if (node != null && opened(node)) {
            runtime.log("OFF_TRAIL_EXCEPTION_EXITED reason=SEEN_PORTAL portal=" + node.id() + " result=" + result + " kept=true");
        }
    }

    public HunterCrossing openCrossing() {
        if (crossings.isEmpty()) return null;
        HunterCrossing crossing = crossings.getLast();
        return crossing.to() == session.dimension() ? crossing : null;
    }

    public boolean endSide() {
        HunterCrossing crossing = openCrossing();
        endedCrossing = crossing == null ? null : crossing.id();
        return crossing != null;
    }

    public boolean sideEnded() {
        HunterCrossing crossing = openCrossing();
        return crossing != null && crossing.id().equals(endedCrossing);
    }

    public List<HunterCrossing> crossings() { return List.copyOf(crossings); }

    public List<HunterCrossing> savedCrossings() { return crossings.stream().filter(crossing -> !crossing.synthetic()).toList(); }

    public boolean pushCrossing(HunterCrossing value) { return crossings.add(value); }

    public boolean crossingsAddAll(java.util.Collection<? extends HunterCrossing> values) { return crossings.addAll(values); }

    public void clearCrossings() {
        crossings.clear();
        endedCrossing = null;
    }

    public List<HunterCrossing> dropStale(HunterDimension current) {
        List<HunterCrossing> dropped = new ArrayList<>();
        while (!crossings.isEmpty() && crossings.getLast().to() != current) dropped.add(crossings.removeLast());
        return dropped;
    }

    public List<HunterCrossing> closeReturned() {
        List<HunterCrossing> closed = new ArrayList<>();
        while (crossings.size() >= 2 && reverses(crossings.get(crossings.size() - 2), crossings.getLast())) {
            closed.add(crossings.removeLast());
            closed.add(crossings.removeLast());
        }
        return closed;
    }

    private static boolean reverses(HunterCrossing first, HunterCrossing second) {
        return first.to() == second.from() && first.from() == second.to();
    }

    public HunterCrossing crossingsGet(int index) { return crossings.get(index); }

    public HunterCrossing removeCrossing(int index) { return crossings.remove(index); }

    public boolean crossingsRemoveIf(java.util.function.Predicate<? super HunterCrossing> predicate) { return crossings.removeIf(predicate); }

    public HunterCrossing replaceCrossing(int index, HunterCrossing value) { return crossings.set(index, value); }

    public int crossingsSize() { return crossings.size(); }

    public java.util.stream.Stream<HunterCrossing> crossingsStream() { return crossings.stream(); }

    public HunterPassageZones(HunterRouteSession session, HunterNavigation navigation, HunterRouteRuntime runtime) {
        this.session = session;
        this.navigation = navigation;
        this.runtime = runtime;
    }

}
