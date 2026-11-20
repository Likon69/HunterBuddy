package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.List;
import net.minecraft.server.network.ChunkFilter;

public final class HunterFrontTerrain implements HunterFrontPath.Terrain, HunterFrontGoal.Aim {
    private static final int CELL_BLOCKS = 16;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final HunterRouteSession session;
    private final HunterPilot pilot;
    private final HunterGrid grid;
    private final HunterTrailExclusions exclusions;
    private final int radius;
    private static final byte UNKNOWN = 0;
    private static final byte ALLOWED = 1;
    private static final byte FORBIDDEN = 2;
    private final Long2ByteOpenHashMap forbidden = new Long2ByteOpenHashMap();

    public HunterFrontTerrain(HunterNavigation navigation, HunterPlayerView player, HunterRouteSession session,
                              HunterPilot pilot, HunterGrid grid) {
        this.navigation = navigation;
        this.player = player;
        this.session = session;
        this.pilot = pilot;
        this.grid = grid;
        exclusions = this.navigation.trailExclusions();
        radius = Math.max(1, Math.min(HunterCourseSearch.VIEW_CHUNKS, this.player.viewDistance()));
    }

    @Override public boolean trail(long cell) { return this.navigation.fronts().trail(grid, this.session.dimension(), cell); }

    @Override public boolean front(long cell) { return this.navigation.fronts().front(grid, this.session.dimension(), cell); }

    @Override public boolean inside(long cell) { return this.navigation.fronts().inside(HunterCell.key(this.navigation.x(), this.navigation.z()), cell); }

    @Override public boolean fresh(long cell) { return !grid.wasReceived(cell); }

    @Override public boolean step(long from, long to) { return !forbidden(to) && exclusions.allowedStep(from, to); }

    private boolean forbidden(long cell) {
        byte known = forbidden.get(cell);
        if (known == UNKNOWN) {
            known = exclusions.forbidden(cell) ? FORBIDDEN : ALLOWED;
            forbidden.put(cell, known);
        }
        return known == FORBIDDEN;
    }

    @Override public boolean towardHighway(List<Long> line) { return exclusions.towardHighway(line); }

    @Override public double travelHeading() {
        double click = this.pilot.clickHeading();
        return Double.isFinite(click) ? click : grid.trailMap().settledHeading();
    }

    @Override public double forwardHeading() { return this.pilot.forwardHeading(); }
    @Override public void behindFronts(int count, boolean closed) { this.pilot.noteBehindFronts(count, closed); }

    @Override public double blocks(long cell) {
        return Math.hypot(this.player.x() - (HunterCell.x(cell) + .5) * CELL_BLOCKS, this.player.z() - (HunterCell.z(cell) + .5) * CELL_BLOCKS);
    }

    @Override public boolean view(long cell) { return inWindow(cell); }

    public boolean waiting() {
        int reach = Math.min(radius, HunterTrailFronts.radius(grid, this.player.viewDistance()));
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            int x = this.navigation.x() + dx;
            int z = this.navigation.z() + dz;
            if (ChunkFilter.isWithinDistance(this.navigation.x(), this.navigation.z(), reach, x, z, false) && !grid.wasReceived(HunterCell.key(x, z))) return true;
        }
        return false;
    }

    @Override public boolean flown(long cell) { return grid.trailMap().followed(cell, grid.trailMap().width()); }

    @Override public boolean inWindow(long cell) {
        return Math.abs(HunterCell.x(cell) - this.navigation.x()) <= radius && Math.abs(HunterCell.z(cell) - this.navigation.z()) <= radius;
    }
}
