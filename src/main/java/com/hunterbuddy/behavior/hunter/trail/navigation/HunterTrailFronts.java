package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

public final class HunterTrailFronts {
    private final HunterTrailChunks chunks;
    private final HunterRouteSession session;
    private final Consumer<String> log;
    private final LongOpenHashSet boundaryEnds = new LongOpenHashSet();
    private long areaRevision;
    private final Long2BooleanOpenHashMap trails = new Long2BooleanOpenHashMap();
    private final Long2BooleanOpenHashMap known = new Long2BooleanOpenHashMap();
    private final Long2BooleanOpenHashMap anyTrails = new Long2BooleanOpenHashMap();
    private long revision = -1;
    private HunterTrailKind kind;
    private long player;
    private long walkedFrom = Long.MIN_VALUE;
    private int radius;
    private long flushes;

    public HunterTrailFronts(HunterTrailChunks chunks, HunterRouteSession session, Consumer<String> log) {
        this.chunks = chunks;
        this.session = session;
        this.log = log;
    }

    private void refreshArea() {
        if (areaRevision == session.areaRevision()) return;
        areaRevision = session.areaRevision();
        known.clear();
        boundaryEnds.clear();
        flushes++;
    }

    public static int radius(HunterGrid grid, int viewDistance) { return grid.measuredVd() > 0 ? grid.measuredVd() : viewDistance; }

    public long flushes() { refreshArea(); return flushes; }

    public void refresh(HunterGrid grid, long cell, int pending) {
        refreshArea();
        if (grid.perceptionRevision() != revision || chunks.kind() != kind) {
            kind = chunks.kind();
            trails.clear();
            anyTrails.clear();
            known.clear();
            flushes++;
            revision = grid.perceptionRevision();
        }
        if (cell != player || pending != radius) {
            known.clear();
            flushes++;
            player = cell;
            radius = pending;
        }
    }

    boolean trail(HunterGrid grid, HunterDimension dimension, long cell) {
        return trails.computeIfAbsent(cell, (LongPredicate) key -> chunks.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)).trail());
    }

    public boolean front(HunterGrid grid, HunterDimension dimension, long cell) {
        refreshArea();
        if (session.outsideArea(dimension, cell)) return false;
        return known.computeIfAbsent(cell, (LongPredicate) key -> trail(grid, dimension, key) && touchesNeverLoaded(grid, dimension, key));
    }

    public boolean walkDue(long from) {
        if (chunks.kind() == HunterTrailKind.BOTH && session.area() == null || from == walkedFrom) return false;
        walkedFrom = from;
        return true;
    }

    boolean anyTrail(HunterGrid grid, HunterDimension dimension, long cell) {
        return anyTrails.computeIfAbsent(cell, (LongPredicate) key -> chunks.rawEra(grid, dimension, HunterCell.x(key), HunterCell.z(key)).trail());
    }

    boolean anyFront(HunterGrid grid, HunterDimension dimension, long cell) {
        refreshArea();
        return !session.outsideArea(dimension, cell) && anyTrail(grid, dimension, cell) && touchesNeverLoaded(grid, dimension, cell);
    }

    public boolean inside(long center, long cell) {
        int regions = chunks.reliableRegions();
        return near(HunterCell.x(center), HunterCell.x(cell), regions) && near(HunterCell.z(center), HunterCell.z(cell), regions);
    }

    private static boolean near(int from, int to, int regions) {
        return Math.abs(Math.floorDiv(from, HunterRegion.CHUNKS) - Math.floorDiv(to, HunterRegion.CHUNKS)) <= regions;
    }

    private boolean touchesNeverLoaded(HunterGrid grid, HunterDimension dimension, long cell) {
        boolean outside = false;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            int x = HunterCell.x(cell) + dx, z = HunterCell.z(cell) + dz;
            if (!chunks.neverLoaded(grid, dimension, x, z)) continue;
            if (!session.outsideArea(dimension, HunterCell.key(x, z))) return true;
            outside = true;
        }
        if (outside && boundaryEnds.add(cell)) log.accept("AREA_FRONT_END cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell) + " reason=boundary");
        return false;
    }
}
