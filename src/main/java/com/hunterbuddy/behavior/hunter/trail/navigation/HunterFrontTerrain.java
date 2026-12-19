package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.List;
import net.minecraft.server.level.ChunkTrackingView;

public final class HunterFrontTerrain implements HunterFrontPath.Terrain, HunterFrontGoal.Aim {
    private static final int CELL_BLOCKS = 16;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final HunterRouteSession session;
    private final HunterPilot pilot;
    private final HunterGrid grid;
    private final HunterTrailExclusions exclusions;
    private final int radius;
    private final java.util.Set<Long> held = new java.util.HashSet<>();
    private static final byte UNKNOWN = 0;
    private static final byte ALLOWED = 1;
    private static final byte FORBIDDEN = 2;
    private long areaRevision;
    private boolean seeing;
    private final Long2ByteOpenHashMap forbidden = new Long2ByteOpenHashMap();

    public HunterFrontTerrain(HunterNavigation navigation, HunterPlayerView player, HunterRouteSession session,
                              HunterPilot pilot, HunterGrid grid) {
        this.navigation = navigation;
        this.player = player;
        this.session = session;
        this.pilot = pilot;
        this.grid = grid;
        exclusions = navigation.trailExclusions();
        areaRevision = session.areaRevision();
        radius = Math.max(1, Math.min(HunterCourseSearch.VIEW_CHUNKS, player.viewDistance()));
    }

    public HunterFrontTerrain seeing() {
        seeing = true;
        return this;
    }

    @Override public boolean trail(long cell) {
        return seeing ? navigation.fronts().anyTrail(grid, session.dimension(), cell)
            : !exclusions.outsideArea(cell) && navigation.fronts().trail(grid, session.dimension(), cell);
    }

    @Override public boolean front(long cell) {
        return seeing ? navigation.fronts().anyFront(grid, session.dimension(), cell) : navigation.fronts().front(grid, session.dimension(), cell);
    }

    @Override public boolean inside(long cell) { return navigation.fronts().inside(HunterCell.key(navigation.x(), navigation.z()), cell); }

    @Override public boolean fresh(long cell) { return !grid.wasReceived(cell); }

    @Override public boolean step(long from, long to) {
        return !forbidden(to) && (seeing ? exclusions.allowedStepWithoutArea(from, to) : exclusions.allowedStep(from, to));
    }

    private boolean forbidden(long cell) {
        if (areaRevision != session.areaRevision()) {
            areaRevision = session.areaRevision();
            forbidden.clear();
            held.clear();
        }
        byte known = forbidden.get(cell);
        if (known == UNKNOWN) {
            known = (seeing ? exclusions.forbiddenWithoutArea(cell) : exclusions.forbidden(cell)) ? FORBIDDEN : ALLOWED;
            forbidden.put(cell, known);
        }
        return known == FORBIDDEN;
    }

    @Override public boolean towardHighway(List<Long> line) { return exclusions.towardHighway(line); }

    @Override public double travelHeading() {
        return grid.trailMap().settledHeading();
    }

    @Override public double forwardHeading() { return pilot.forwardHeading(); }
    @Override public double missionHeading() { return pilot.missionHeading(); }
    @Override public void behindFronts(int count, boolean closed) {
        if (!seeing) pilot.noteBehindFronts(count, closed);
    }
    @Override public boolean projectedKnown(long cell) { return navigation.aboveKnownTrail(cell); }
    @Override public void aboveKnown(int count) {
        if (!seeing) pilot.noteAboveKnown(count);
    }
    @Override public boolean skippedFront(long cell) { return pilot.frontSkipped(cell); }

    @Override public double blocks(long cell) {
        return Math.hypot(player.x() - (HunterCell.x(cell) + .5) * CELL_BLOCKS, player.z() - (HunterCell.z(cell) + .5) * CELL_BLOCKS);
    }

    @Override public boolean view(long cell) { return inWindow(cell); }

    public boolean ahead(long here, long cell) { return HunterFrontPath.forward(this, here, cell); }

    public boolean waiting() {
        int reach = Math.min(radius, HunterTrailFronts.radius(grid, player.viewDistance()));
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            int x = navigation.x() + dx;
            int z = navigation.z() + dz;
            long cell = HunterCell.key(x, z);
            if (ChunkTrackingView.isWithinDistance(navigation.x(), navigation.z(), reach, x, z, false)
                && !exclusions.outsideArea(cell) && !grid.wasReceived(cell)) return true;
        }
        return false;
    }

    @Override public boolean flown(long cell) { return grid.trailMap().followed(cell, grid.trailMap().width()); }

    @Override public boolean overflown(long cell) { return grid.wasFlown(cell); }

    @Override public boolean inWindow(long cell) {
        return (seeing || !exclusions.outsideArea(cell)) && (within(cell, radius) || held(cell));
    }

    public int heldFronts() { return held.size(); }

    public int windowRadius() { return radius; }

    private boolean within(long cell, int reach) {
        return Math.abs(HunterCell.x(cell) - navigation.x()) <= reach && Math.abs(HunterCell.z(cell) - navigation.z()) <= reach;
    }

    private boolean held(long cell) {
        Long goal = pilot.producedFront();
        boolean kept = goal != null && HunterFrontPath.cellsApart(cell, goal) <= HunterFrontPath.SAME_FRONT_CELLS
            && within(cell, radius + HunterFrontPath.SAME_FRONT_CELLS);
        if (kept) held.add(cell);
        return kept;
    }
}
