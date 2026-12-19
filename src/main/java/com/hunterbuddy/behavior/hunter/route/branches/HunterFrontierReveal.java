package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCourseSearch;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterWorldEdge;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ChunkTrackingView;

final class HunterFrontierReveal {
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRouteRuntime runtime;
    private final HunterPlayerView player;
    private final HunterSettings settings;
    private final HunterUserPortals userPortals;

    private static final int CELL_BLOCKS = 16;
    private static final int BUDGET = 50;
    private final Map<String, Entry> entries = new HashMap<>();
    private final Set<String> skipped = new HashSet<>();
    private final Map<Integer, Integer> discExtents = new HashMap<>();
    private HunterGrid owner;
    private HunterTrailExclusions forbidden;
    private Exclusions exclusions;
    private long stamp;
    private boolean windowLogged;
    private boolean dirtyTurn;

    void reset() {
        entries.clear();
        skipped.clear();
        owner = null;
        forbidden = null;
        exclusions = null;
        dirtyTurn = false;
    }

    void retain(HunterGrid grid) {
        if (owner != grid) {
            entries.clear();
            skipped.clear();
            grid.drainChangedRegions();
            exclusions = null;
            owner = grid;
        }
        entries.keySet().retainAll(grid.frontier().keySet());
        skipped.retainAll(grid.frontier().keySet());
        forbidden = navigation.trailExclusions();
        Exclusions current = new Exclusions(grid.portalEpoch(), userPortals.state(), settings.integer("modern-highway-corridor"));
        if (!current.equals(exclusions)) {
            entries.values().forEach(Entry::forget);
            exclusions = current;
        }
        Set<Long> changed = grid.drainChangedRegions();
        if (!changed.isEmpty()) for (Entry entry : entries.values()) if (entry.touches(changed)) entry.markDirty();
        recheckOldestRefusal(grid);
    }

    boolean candidate(HunterGrid grid, HunterFrontier frontier) {
        if (judge(grid, frontier)) {
            skipped.remove(frontier.id());
            return true;
        }
        if (skipped.add(frontier.id())) runtime.log("FRONTIER_SKIPPED_NO_FRONT id=" + frontier.id() + " target=" + HunterCell.x(frontier.target())
            + "," + HunterCell.z(frontier.target()));
        return false;
    }

    private void recheckOldestRefusal(HunterGrid grid) {
        long flush = navigation.fronts().flushes();
        long player = HunterCell.key(navigation.x(), navigation.z());
        int regions = navigation.trailChunks().reliableRegions();
        Entry active = null;
        for (Entry entry : entries.values()) if (entry.scan != null) active = entry;
        if (active != null && (!active.refused() || active.outside(HunterCell.x(player), HunterCell.z(player), regions))) {
            active.scan = null;
            active = null;
        }
        if (active == null) active = nextDue(flush, player, regions);
        if (active == null) return;
        if (active.scan == null) active.begin(flush);
        advance(grid, active, BUDGET);
    }

    private Entry nextDue(long flush, long player, int regions) {
        Entry oldest = null;
        Entry oldestDirty = null;
        for (Entry entry : entries.values()) {
            boolean due = entry.refused() && (entry.dirty || entry.verdictFlush != flush) && !entry.outside(HunterCell.x(player), HunterCell.z(player), regions);
            if (!due) continue;
            if (oldest == null || entry.stamp < oldest.stamp) oldest = entry;
            if (entry.dirty && (oldestDirty == null || entry.stamp < oldestDirty.stamp)) oldestDirty = entry;
        }
        Entry chosen = dirtyTurn && oldestDirty != null ? oldestDirty : oldest;
        if (chosen != null) dirtyTurn = !dirtyTurn;
        return chosen;
    }

    private boolean judge(HunterGrid grid, HunterFrontier frontier) {
        logWindow();
        Entry entry = entry(grid, frontier);
        long player = HunterCell.key(navigation.x(), navigation.z());
        int regions = navigation.trailChunks().reliableRegions();
        if (entry.outside(HunterCell.x(player), HunterCell.z(player), regions)) {
            if (session.area() != null && (entry.refused() || !grid.touchesUnreceived(frontier.target(), cell -> !session.outsideArea(session.dimension(), cell)))) return false;
            entry.settle(true, null, ++stamp, navigation.fronts().flushes());
            return true;
        }
        if (entry.known && entry.candidate && entry.witness != null && stillFront(grid, player, entry.witness)) return true;
        if (entry.refused()) return false;
        entry.begin(navigation.fronts().flushes());
        advance(grid, entry, Integer.MAX_VALUE);
        return entry.candidate;
    }

    private Entry entry(HunterGrid grid, HunterFrontier frontier) {
        HunterTrailMap.Branch branch = frontier.segment().isEmpty() ? null : grid.trailMap().branch(frontier.segment());
        int view = Math.max(1, Math.min(HunterCourseSearch.VIEW_CHUNKS, player.viewDistance()));
        int reach = Math.min(view, HunterTrailFronts.radius(grid, player.viewDistance()));
        Entry entry = entries.get(frontier.id());
        if (entry != null && entry.target == frontier.target() && entry.reach == reach && entry.sameBranch(branch)) return entry;
        entry = new Entry(frontier.target(), branch, reach, extent(reach), HunterWorldEdge.blocks(session.dimension()) / CELL_BLOCKS);
        entries.put(frontier.id(), entry);
        return entry;
    }

    private boolean stillFront(HunterGrid grid, long player, long cell) {
        return navigation.fronts().inside(player, cell) && !forbidden.forbidden(cell) && navigation.fronts().front(grid, session.dimension(), cell);
    }

    private void advance(HunterGrid grid, Entry entry, int budget) {
        Scan scan = entry.scan;
        int tested = 0;
        while (scan.center() < entry.cells.size()) {
            long center = entry.cells.get(scan.center());
            int centerX = HunterCell.x(center);
            int centerZ = HunterCell.z(center);
            while (scan.dx() <= entry.reach) {
                while (scan.dz() <= entry.reach) {
                    int x = centerX + scan.dx();
                    int z = centerZ + scan.dz();
                    scan.advanceRow();
                    if (!ChunkTrackingView.isWithinDistance(centerX, centerZ, entry.reach, x, z, false) || Math.abs(x) > entry.limit || Math.abs(z) > entry.limit) continue;
                    long cell = HunterCell.key(x, z);
                    if (!scan.testCell(cell)) continue;
                    if (!forbidden.forbidden(cell) && navigation.fronts().front(grid, session.dimension(), cell)) {
                        entry.settle(true, cell, ++stamp, scan.flush());
                        return;
                    }
                    if (++tested >= budget) return;
                }
                scan.advanceColumn(entry.reach);
            }
            scan.advanceCenter(entry.reach);
        }
        entry.settle(false, null, ++stamp, scan.flush());
    }

    private int extent(int reach) {
        return discExtents.computeIfAbsent(reach, value -> {
            int widest = 0;
            for (int dx = -value; dx <= value; dx++) for (int dz = -value; dz <= value; dz++) {
                if (ChunkTrackingView.isWithinDistance(0, 0, value, dx, dz, false)) widest = Math.max(widest, Math.abs(dx));
            }
            return widest;
        });
    }

    private void logWindow() {
        if (windowLogged) return;
        windowLogged = true;
        int regions = navigation.trailChunks().reliableRegions();
        runtime.log("FRONT_WINDOW regions=" + regions + " chunks=" + (2L * regions + 1) * HunterRegion.CHUNKS);
    }

    private record Exclusions(long portals, HunterUserPortals.State user, int corridor) {}

    private static final class Scan {
        private final long flush;
        private final Set<Long> tested = new HashSet<>();
        private int center;
        private int dx;
        private int dz;

        Scan(long flush, int start) {
            this.flush = flush;
            dx = start;
            dz = start;
        }

        int center() { return center; }
        int dx() { return dx; }
        int dz() { return dz; }
        long flush() { return flush; }

        void advanceRow() { dz++; }
        void advanceColumn(int reach) { dz = -reach; dx++; }
        void advanceCenter(int reach) { center++; dx = -reach; }
        boolean testCell(long cell) { return tested.add(cell); }
    }

    private static final class Entry {
        final long target;
        final HunterTrailMap.Branch branch;
        final int reach;
        final int limit;
        final List<Long> cells;
        final Set<Long> regions = new HashSet<>();
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        boolean known;
        boolean candidate;
        boolean dirty;
        Long witness;
        long stamp;
        long verdictFlush;
        Scan scan;

        Entry(long target, HunterTrailMap.Branch branch, int reach, int extent, int limit) {
            this.target = target;
            this.branch = branch;
            this.reach = reach;
            this.limit = limit;
            cells = branch == null ? List.of(target) : branch.line();
            for (long cell : cells) {
                int x = HunterCell.x(cell);
                int z = HunterCell.z(cell);
                touch(x, z);
                minX = Math.min(minX, x - extent);
                maxX = Math.max(maxX, x + extent);
                minZ = Math.min(minZ, z - extent);
                maxZ = Math.max(maxZ, z + extent);
            }
            if (Math.min(minX, minZ) < -limit || Math.max(maxX, maxZ) > limit) clipExtents();
        }

        boolean sameBranch(HunterTrailMap.Branch other) { return branch == other || branch != null && other != null && branch.line().equals(other.line()); }

        boolean refused() { return known && !candidate; }

        boolean outside(int playerX, int playerZ, int windowRegions) {
            if (minX > maxX) return false;
            int regionX = Math.floorDiv(playerX, HunterRegion.CHUNKS);
            int regionZ = Math.floorDiv(playerZ, HunterRegion.CHUNKS);
            return Math.floorDiv(minX, HunterRegion.CHUNKS) < regionX - windowRegions || Math.floorDiv(maxX, HunterRegion.CHUNKS) > regionX + windowRegions
                || Math.floorDiv(minZ, HunterRegion.CHUNKS) < regionZ - windowRegions || Math.floorDiv(maxZ, HunterRegion.CHUNKS) > regionZ + windowRegions;
        }

        boolean touches(Set<Long> changed) {
            for (long region : changed) if (regions.contains(region)) return true;
            return false;
        }

        void begin(long flush) {
            dirty = false;
            scan = new Scan(flush, -reach);
        }

        void markDirty() { dirty = true; }

        void forget() {
            known = false;
            scan = null;
        }

        void settle(boolean value, Long cell, long at, long flush) {
            known = true;
            candidate = value;
            witness = cell;
            if (value) dirty = false;
            stamp = at;
            verdictFlush = flush;
            scan = null;
        }

        private void touch(int x, int z) {
            int fromX = Math.floorDiv(x - reach - 1, HunterRegion.CHUNKS);
            int toX = Math.floorDiv(x + reach + 1, HunterRegion.CHUNKS);
            int fromZ = Math.floorDiv(z - reach - 1, HunterRegion.CHUNKS);
            int toZ = Math.floorDiv(z + reach + 1, HunterRegion.CHUNKS);
            for (int regionX = fromX; regionX <= toX; regionX++) for (int regionZ = fromZ; regionZ <= toZ; regionZ++) regions.add(HunterCell.key(regionX, regionZ));
        }

        private void clipExtents() {
            minX = Integer.MAX_VALUE;
            maxX = Integer.MIN_VALUE;
            minZ = Integer.MAX_VALUE;
            maxZ = Integer.MIN_VALUE;
            for (long center : cells) {
                int centerX = HunterCell.x(center);
                int centerZ = HunterCell.z(center);
                for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    if (!ChunkTrackingView.isWithinDistance(centerX, centerZ, reach, x, z, false) || Math.abs(x) > limit || Math.abs(z) > limit) continue;
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minZ = Math.min(minZ, z);
                    maxZ = Math.max(maxZ, z);
                }
            }
        }
    }

    HunterFrontierReveal(HunterNavigation navigation, HunterRouteSession session, HunterRouteRuntime runtime, HunterPlayerView player, HunterSettings settings,
        HunterUserPortals userPortals) {
        this.navigation = navigation;
        this.session = session;
        this.runtime = runtime;
        this.player = player;
        this.settings = settings;
        this.userPortals = userPortals;
    }

}
