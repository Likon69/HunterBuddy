package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

final class HunterTrailRecon {
    private static final int REMEMBERED_ORIGINS = 16;
    private static final int ARRIVAL_CELLS = (int) Math.ceil(BaritoneElytraTo.ARRIVAL_RANGE / HunterPilotCourse.CELL_BLOCKS);

    private record Line(HunterDimension dimension, long origin, double heading, int exit) {}

    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterPilotPosition position;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;
    private final HunterStallClock progress = new HunterStallClock();
    private final Deque<Line> probed = new ArrayDeque<>();
    private final LongOpenHashSet resumed = new LongOpenHashSet();
    private Line active;
    private long consultedAt;

    HunterTrailRecon(HunterNavigation navigation, HunterRouteSession session, HunterPilotPosition position,
                     HunterRunState runState, HunterRouteRuntime runtime) {
        this.navigation = navigation;
        this.session = session;
        this.position = position;
        this.runState = runState;
        this.runtime = runtime;
    }

    Optional<HunterFrontPath.Found> advance(long here, HunterFrontTerrain terrain) {
        long now = runState.clockTick();
        if (active != null && (now - consultedAt > HunterPilotCandidates.PAUSE_CAP_TICKS || over(here, terrain))) active = null;
        consultedAt = now;
        if (active == null) begin(here, terrain);
        return active == null ? Optional.empty() : toward(here, terrain);
    }

    void follow(long here, int window) {
        if (probed.isEmpty() || resumed.size() >= window) return;
        if (navigation.trailChunks().era(position.grid(), session.dimension(), HunterCell.x(here), HunterCell.z(here)).trail()) resumed.add(here);
    }

    private boolean over(long here, HunterFrontTerrain terrain) {
        if (active.dimension() != session.dimension()) return true;
        int remaining = active.exit() - travelled(here);
        return remaining <= 0 || HunterFrontPath.cellsApart(here, active.origin()) >= 2 * terrain.windowRadius()
            || progress.noProgress(remaining, runState.clockTick());
    }

    private void begin(long here, HunterFrontTerrain terrain) {
        Double heading = position.grid().trailMap().followedHeading();
        if (heading == null || !rearmed(terrain.windowRadius()) || probedNear(here, terrain.windowRadius())) return;
        int exit = bandExit(here, heading, terrain.windowRadius());
        if (exit == 0 || !unknownAlong(here, heading, 2 * terrain.windowRadius())) return;
        active = new Line(session.dimension(), here, heading, exit);
        remember(active);
        resumed.clear();
        progress.reset();
        runtime.log("TRAIL_RECON from=" + HunterCell.x(here) + "," + HunterCell.z(here) + " exit=" + HunterCell.x(along(here, heading, exit))
            + "," + HunterCell.z(along(here, heading, exit)) + " heading=" + Math.round(Math.toDegrees(heading)));
    }

    private int bandExit(long origin, double heading, int window) {
        boolean entered = false;
        int exit = 0;
        for (int step = 1; step <= 2 * window; step++) {
            long cell = along(origin, heading, step);
            if (navigation.trailChunks().interrupts(position.grid(), session.dimension(), HunterCell.x(cell), HunterCell.z(cell))) {
                entered |= step <= window;
                exit = 0;
            } else if (entered && exit == 0) exit = step;
        }
        return exit;
    }

    private boolean unknownAlong(long origin, double heading, int reach) {
        for (int step = 1; step <= reach; step++) {
            long cell = along(origin, heading, step);
            if (navigation.trailChunks().neverLoaded(position.grid(), session.dimension(), HunterCell.x(cell), HunterCell.z(cell))) return true;
        }
        return false;
    }

    private Optional<HunterFrontPath.Found> toward(long here, HunterFrontTerrain terrain) {
        int from = Math.max(0, travelled(here));
        long previous = here;
        for (int step = from + 1; step <= Math.min(from + terrain.windowRadius(), active.exit() + ARRIVAL_CELLS); step++) {
            long cell = along(active.origin(), active.heading(), step);
            if (!terrain.inWindow(cell) || !terrain.step(previous, cell)) break;
            previous = cell;
        }
        if (previous == here) return Optional.empty();
        return Optional.of(new HunterFrontPath.Found(HunterFrontPath.Outcome.RETURN, HunterTopology.interpolate(here, previous),
            false, List.of(), HunterFrontPath.NONE));
    }

    private int travelled(long here) {
        return (int) Math.round((HunterCell.x(here) - HunterCell.x(active.origin())) * Math.cos(active.heading())
            + (HunterCell.z(here) - HunterCell.z(active.origin())) * Math.sin(active.heading()));
    }

    private boolean rearmed(int window) {
        return probed.isEmpty() || probed.getLast().dimension() != session.dimension() || resumed.size() >= window;
    }

    private boolean probedNear(long origin, int radius) {
        return probed.stream().anyMatch(line -> line.dimension() == session.dimension() && HunterFrontPath.cellsApart(line.origin(), origin) <= radius);
    }

    private void remember(Line line) {
        probed.addLast(line);
        if (probed.size() > REMEMBERED_ORIGINS) probed.removeFirst();
    }

    private static long along(long origin, double heading, int step) {
        return HunterCell.key(HunterCell.x(origin) + (int) Math.round(step * Math.cos(heading)),
            HunterCell.z(origin) + (int) Math.round(step * Math.sin(heading)));
    }
}
