package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterCruiseAltitude;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import java.util.function.LongConsumer;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowerState;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndCause;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTipReader;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCrossedCells;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.util.TrailHeading;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterModernTrail {
    private static final int HEADING_DELAY_TICKS = 40;
    private static final int MAX_ESCAPES = 3;
    private static final int OBSERVATION_TICKS = 20;
    private static final int MAX_UNSEEN_ADVANCE_CHUNKS = 4;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int CHUNK_CENTER = BLOCKS_PER_CHUNK / 2;
    private static final long NOT_OFF_BRANCH = Long.MIN_VALUE;
    private static final long HELD_LOG_TICKS = 20;
    private double reference;
    private long heldLoggedTick = Long.MIN_VALUE / 2;
    private HunterViewEnd unseenEnd;
    private BlockPos unseenTarget;
    private int probeIndex;
    private final HunterSettings settings;
    private final TrailHeading trailHeading = new TrailHeading();
    private final Deque<Double> headingHistory = new ArrayDeque<>();
    private boolean arrival;
    private boolean returning;
    private boolean escaping;
    private HunterMapView view;
    private HunterViewInput viewInput;
    private final HunterRouteRuntime runtime;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final WorldReader world;
    private final HunterRouteSession session;
    private boolean live;
    private HunterModernTrail.ApproachStart approachStart;
    private BlockPos spent;
    private BlockPos turn;
    private Long observedCell;
    private long observedTick = -20;
    private long observedArea;
    private long observedPerception = Long.MIN_VALUE;
    private double followed;
    private double approach;
    private double followX = Double.NaN;
    private double followZ = Double.NaN;
    private long followTick = -1;
    private int escapes;
    private boolean offBranchLogged;
    private boolean reengageSkippedLogged;
    private long offBranchSince = NOT_OFF_BRANCH;
    private long gainTick = -1;
    private long followedGainTick = -1;
    private double gained;



    public HunterModernTrail(HunterSettings settings, double direction, boolean arrival,
                             HunterRouteRuntime runtime, HunterNavigation navigation, HunterPlayerView player,
                             WorldReader world, HunterRouteSession session) {
        this.runtime = runtime;
        this.navigation = navigation;
        this.player = player;
        this.world = world;
        this.session = session;
        this.settings = settings;
        this.arrival = arrival;
        resetHeading(Math.toDegrees(direction) - 90);
    }

    public void goLive() { live = true; }

    public boolean observe(TickContext ctx, HunterGrid grid, HunterDimension dimension,
                           int radius, HunterTuning tuning, Runnable retrySeed, LongConsumer reengage) {
        if (returning || grid == null) return false;
        noteMapProgress(ctx, grid);
        long cell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        if (observedArea != session.areaRevision()) {
            observedArea = session.areaRevision();
            resetUnseen();
            observedCell = null;
        }
        if (view != null && observedCell != null && observedCell == cell && observedPerception == grid.perceptionRevision()
            && ctx.tick() - observedTick < OBSERVATION_TICKS) return false;
        forgetSpentIfFar(ctx, radius);
        grid.trailMap().logger(!live ? line -> {} : runtime::log, ctx.tick());
        grid.trailMap().crossingAngle(settings.decimal("crossing-angle"));
        if (live && grid.trailMap().engaged() == null) retrySeed.run();
        viewInput = new HunterViewInput(ctx.sensors().x(), ctx.sensors().z(), steadyHeading(), radius);
        view = view(grid, dimension, viewInput);
        if (view.hasVisibleContinuation()) resetUnseen();
        boolean offBranch = view.state() == HunterMapView.EndState.OFF_BRANCH;
        if (offBranch && !offBranchLogged && live)
            runtime.log("OFF_BRANCH branch=" + view.branchId() + " cursor=" + Math.round(view.cursor()));
        offBranchLogged = offBranch;
        if (offBranch) reengageWhenStuck(ctx, grid, navigation.era(grid, dimension, HunterCell.x(cell), HunterCell.z(cell)).trail(), reengage);
        else {
            offBranchSince = NOT_OFF_BRANCH;
            reengageSkippedLogged = false;
        }
        if (Double.isFinite(view.averageHeading())) {
            if (arrival) resetHeading(Math.toDegrees(view.averageHeading()) - 90);
            else if (grid.trailMap().engaged() == null && Math.cos(view.averageHeading() - referenceHeading()) < 0) holdHeading(ctx, view.averageHeading());
            else setWanted(view.averageHeading());
        }
        if (!view.lost()) { arrival = false; escaping = false; }
        observedCell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        observedTick = ctx.tick();
        observedPerception = grid.perceptionRevision();
        if (live) runtime.prioritizeTrailEnd(view.cap() != null ? view.cap() : cell);
        return true;
    }

    private void reengageWhenStuck(TickContext ctx, HunterGrid grid, boolean onTrail, LongConsumer reengage) {
        if (offBranchSince == NOT_OFF_BRANCH) offBranchSince = ctx.tick();
        long off = ctx.tick() - offBranchSince;
        if (!live || off < HunterTrailMap.REENGAGE_TICKS) return;
        boolean under = grid.trailMap().under(new HunterGroundPoint(viewInput.x() / 16, viewInput.z() / 16));
        if (!onTrail || under) {
            noteReengageSkipped(onTrail, under, off);
            return;
        }
        reengage.accept(off);
        offBranchSince = ctx.tick();
    }

    private void noteReengageSkipped(boolean onTrail, boolean under, long off) {
        if (reengageSkippedLogged) return;
        reengageSkippedLogged = true;
        runtime.log("MAP_REENGAGE_SKIPPED onTrail=" + onTrail + " under=" + under + " off=" + off);
    }

    private HunterMapView view(HunterGrid grid, HunterDimension dimension, HunterViewInput input) {
        return new HunterMapView(new HunterMapView.Input(grid, dimension, navigation, new HunterGroundPoint(input.x() / 16, input.z() / 16)),
            new HunterMapView.Policy(steadyHeading(), settings.integer("modern-follow-chunks"),
                new HunterTrailExclusions(dimension, settings, session, cell -> live && navigation.userPortalCell(cell))));
    }

    public void noteFollow(TickContext ctx, HunterHighways highways, HunterDimension dimension) {
        double x = ctx.sensors().x();
        double z = ctx.sensors().z();
        double step = followTick >= 0 && ctx.tick() - followTick == 1 ? Math.hypot(x - followX, z - followZ) : 0;
        double delayedHeading = headingHistory.isEmpty() ? steadyHeading() : headingHistory.peekFirst();
        if (!highways.relevant(dimension, x, z, settings.decimal("highway-relevance-blocks"))) {
            approach = 0;
            approachStart = null;
        } else if (Double.isFinite(followX) && Double.isFinite(followZ) && step > 0
            && highways.distance(dimension, followX, followZ) - highways.distance(dimension, x, z) > 0.5 * step) {
            if (approach == 0) {
                BlockPos position = new BlockPos((int) Math.floor(followX), ctx.sensors().feetY(), (int) Math.floor(followZ));
                approachStart = new HunterModernTrail.ApproachStart(position, delayedHeading);
            }
            approach += step;
        } else {
            approach = Math.max(0, approach - step);
            if (approach == 0) approachStart = null;
        }
        if (followedGainTick != ctx.tick()) {
            followed += gain(ctx.tick());
            followedGainTick = ctx.tick();
        }
        followX = x;
        followZ = z;
        followTick = ctx.tick();
        headingHistory.addLast(steadyHeading());
        while (headingHistory.size() > HEADING_DELAY_TICKS) headingHistory.removeFirst();
    }

    boolean unseenProbesUnloaded() { return view != null && view.unseenAhead(); }
    boolean unseenProbesPending() { return view != null && view.unseenAhead(); }
    boolean probesConfirmed(boolean continuing) { return view != null && view.closed() && !continuing; }

    private void noteMapProgress(TickContext ctx, HunterGrid grid) {
        if (gainTick == ctx.tick()) return;
        gainTick = ctx.tick();
        gained = grid.trailMap().project(new HunterGroundPoint(ctx.sensors().x() / BLOCKS_PER_CHUNK, ctx.sensors().z() / BLOCKS_PER_CHUNK));
        HunterTrailMap.Branch branch = grid.trailMap().branch(grid.trailMap().engaged());
        if (branch != null && gained > 0) {
            HunterRegion region = grid.regions().get(branch.owner());
            if (region != null) region.changes().noteChanged();
        }
    }

    double gain(long tick) { return tick == gainTick ? gained : 0; }

    boolean unseenAdvanceDue(boolean continuing, Long fallback) {
        if (returning || view == null || view.branchId() == null || continuing) return false;
        return (view.state() == HunterMapView.EndState.WAIT || view.state() == HunterMapView.EndState.CLOSED)
            && !unseenCorridor(fallback);
    }

    boolean unseenCorridor(Long fallback) {
        if (view != null && view.endCause() == HunterEndCause.CORRIDOR) return true;
        if (unseenTarget == null && !unseenProbesPending()) return false;
        HunterViewEnd origin = advanceOrigin(fallback);
        HunterTrailExclusions exclusions = navigation.trailExclusions();
        for (int probe = 0; probe < 4; probe++) {
            double angle = origin.direction() + probe * Math.PI / 2;
            long end = HunterCell.key((int) Math.round(HunterCell.x(origin.cap()) + Math.cos(angle) * MAX_UNSEEN_ADVANCE_CHUNKS),
                (int) Math.round(HunterCell.z(origin.cap()) + Math.sin(angle) * MAX_UNSEEN_ADVANCE_CHUNKS));
            List<Long> path = HunterTopology.interpolate(origin.cap(), end);
            if (exclusions.permitted(path).size() == path.size() && !exclusions.towardHighway(path)) return false;
        }
        return true;
    }

    private HunterViewEnd advanceOrigin(Long fallback) {
        if (view != null && view.end() != null) return view.end();
        long cell = fallback != null ? fallback : viewInput != null
            ? HunterCell.key((int) Math.floor(viewInput.x() / BLOCKS_PER_CHUNK), (int) Math.floor(viewInput.z() / BLOCKS_PER_CHUNK))
            : HunterCell.key(navigation.x(), navigation.z());
        return new HunterViewEnd(cell, steadyHeading());
    }

    public void resumeUnseenEnd(HunterViewEnd end) { unseenEnd = end; }

    private static HunterGroundPoint endPoint(HunterViewEnd end) {
        return new HunterGroundPoint(HunterCell.x(end.cap()) * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER,
            HunterCell.z(end.cap()) * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER);
    }

    void noteVisibleFollow() {
        if (view != null && view.hasVisibleContinuation()) resetUnseen();
    }

    void resetUnseen() {
        unseenEnd = null;
        unseenTarget = null;
        probeIndex = 0;
    }

    BlockPos advanceUnseen(Sensors sensors, Long fallback) {
        if (!live) return null;
        HunterViewEnd currentEnd = advanceOrigin(fallback);
        if (unseenEnd != null && unseenEnd.cap() != currentEnd.cap()) resetUnseen();
        double speed = Math.hypot(sensors.velocityX(), sensors.velocityZ());
        double margin = 64 + speed * (settings.integer("native-retarget-min-ticks") + 2);
        HunterGroundPoint player = new HunterGroundPoint(sensors.x(), sensors.z());
        if (unseenTarget != null && observable(player, new HunterGroundPoint(unseenTarget.getX() + .5, unseenTarget.getZ() + .5), margin)) return unseenTarget;
        if (unseenTarget != null) nextUnseenProbe();
        if (unseenEnd == null) unseenEnd = currentEnd;
        HunterGroundPoint origin = endPoint(unseenEnd);
        HunterGrid grid = runtime.regions().grid();
        double reach = Math.max(margin + BLOCKS_PER_CHUNK,
            (HunterTipReader.lobeReach(grid == null ? 1 : grid.trailMap().width()) + 1) * (double) BLOCKS_PER_CHUNK);
        for (int candidate = 0; candidate < 4; candidate++) {
            double angle = unseenEnd.direction() + probeIndex * Math.PI / 2;
            HunterGroundPoint target = new HunterGroundPoint(origin.x() + Math.cos(angle) * reach, origin.z() + Math.sin(angle) * reach);
            if (!observable(player, target, margin)) {
                probeIndex = (probeIndex + 1) % 4;
                continue;
            }
            int y = HunterCruiseAltitude.cruiseY(session.dimension(), settings, world, List.of(player, target), sensors.feetY());
            unseenTarget = BlockPos.ofFloored(target.x(), y, target.z());
            return unseenTarget;
        }
        return null;
    }

    private boolean observable(HunterGroundPoint player, HunterGroundPoint target, double margin) {
        return target.distanceTo(player) > margin && !crossesForbidden(player, target) && !behindOnBranch(target);
    }

    private boolean behindOnBranch(HunterGroundPoint target) {
        HunterGrid grid = runtime.regions().grid();
        HunterBranchProgress progress = grid == null ? null : grid.trailMap().progression();
        return progress != null && progress.behind(target);
    }

    private boolean crossesForbidden(HunterGroundPoint from, HunterGroundPoint to) {
        HunterTrailExclusions exclusions = navigation.trailExclusions();
        HunterGroundPoint start = new HunterGroundPoint(from.x() / BLOCKS_PER_CHUNK, from.z() / BLOCKS_PER_CHUNK);
        HunterGroundPoint end = new HunterGroundPoint(to.x() / BLOCKS_PER_CHUNK, to.z() / BLOCKS_PER_CHUNK);
        for (long cell : HunterCrossedCells.between(start, end)) if (exclusions.forbidden(cell)) return true;
        return false;
    }
    void nextUnseenProbe() { probeIndex = (probeIndex + 1) % 4; unseenTarget = null; }

    boolean advancingUnseen() { return unseenTarget != null; }

    public List<Long> flightLine(List<Long> trail) {
        if (view != null && view.hasVisibleContinuation()) return trail;
        if (!advancingUnseen() || unseenEnd == null) return trail;
        List<Long> probe = HunterTopology.interpolate(unseenEnd.cap(), HunterCell.key(unseenTarget.getX() >> 4, unseenTarget.getZ() >> 4));
        if (probe.size() < 2) return trail;
        List<Long> combined = new ArrayList<>(trail);
        combined.addAll(probe.subList(1, probe.size()));
        return List.copyOf(combined);
    }

    void refresh() { observedTick = -OBSERVATION_TICKS; }

    public double unseenHeading() {
        if (view != null && view.hasVisibleContinuation() && unseenTarget != null)
            return Math.atan2(unseenTarget.getZ() - player.z(), unseenTarget.getX() - player.x());
        return unseenEnd.direction() + probeIndex * Math.PI / 2;
    }

    public boolean unseenAllowed(Long fallback, int x, int z) {
        return unseenTarget != null && !unseenCorridor(fallback)
            && HunterCell.key(x, z) == HunterCell.key(unseenTarget.getX() >> 4, unseenTarget.getZ() >> 4);
    }

    public HunterMapView view() { return view; }

    public Long recoveryTarget(HunterGrid grid, HunterDimension dimension, double x, double z) {
        if (grid.trailMap().engaged() == null) {
            HunterTrailMap.Branch previous = view == null ? null : grid.trailMap().branch(view.branchId());
            List<HunterTrailMap.Branch> candidates = previous == null
                ? grid.trailMap().around((int) Math.floor(x / BLOCKS_PER_CHUNK), (int) Math.floor(z / BLOCKS_PER_CHUNK), this.player.viewDistance())
                : List.of(previous);
            HunterGroundPoint player = new HunterGroundPoint(x / BLOCKS_PER_CHUNK, z / BLOCKS_PER_CHUNK);
            HunterTrailMap.Branch nearest = null;
            long entrance = 0;
            double distance = this.player.viewDistance();
            for (HunterTrailMap.Branch branch : candidates) for (long cell : branch.line()) {
                double next = player.distanceTo(HunterPolyline.point(cell));
                if (next >= distance || session.outsideArea(dimension, cell) || !navigation.knowledge(grid, dimension, cell).trail()) continue;
                nearest = branch;
                entrance = cell;
                distance = next;
            }
            if (nearest != null) grid.trailMap().select(nearest.id(), entrance, steadyHeading());
        }
        viewInput = new HunterViewInput(x, z, steadyHeading(), this.player.viewDistance());
        view = view(grid, dimension, viewInput);
        List<Long> line = view.flightLine(4);
        for (int i = line.size() - 1; i >= 0; i--) {
            long cell = line.get(i);
            double dx = HunterCell.x(cell) * BLOCKS_PER_CHUNK + CHUNK_CENTER - x;
            double dz = HunterCell.z(cell) * BLOCKS_PER_CHUNK + CHUNK_CENTER - z;
            if (dx * Math.cos(view.averageHeading()) + dz * Math.sin(view.averageHeading()) > 1) return cell;
        }
        return null;
    }
    public double steadyHeading() { return Math.toRadians(trailHeading.steady() + 90); }
    public double followed() { return followed; }
    public double approach() { return approach; }
    public ApproachStart approachStart() { return approachStart; }
    public int escapes() { return escapes; }
    public boolean escapeAvailable() { return escapes < MAX_ESCAPES; }
    public boolean returning() { return returning; }
    public boolean escaping() { return escaping; }
    public boolean arrival() { return arrival; }
    public BlockPos spent() { return spent; }
    public BlockPos turnPoint() { return turn; }
    public boolean onlyTowardHighway() {
        return view != null && (view.onlyTowardHighway()
            || !arrival && view.lost() && view.highwayDistance() <= settings.integer("modern-highway-corridor"));
    }

    private void resetHeading(double degrees) {
        trailHeading.reset(degrees);
        reference = degrees;
    }

    private double referenceHeading() { return Math.toRadians(reference + 90); }

    private void holdHeading(TickContext ctx, double average) {
        if (!live || ctx.tick() - heldLoggedTick < HELD_LOG_TICKS) return;
        heldLoggedTick = ctx.tick();
        runtime.log("HEADING_HELD view=" + Math.round(Math.toDegrees(average)) + " kept=" + Math.round(Math.toDegrees(steadyHeading())) + " ref=" + Math.round(Math.toDegrees(referenceHeading())));
    }

    public void setWanted(double direction) { trailHeading.setWanted(Math.toDegrees(direction) - 90); }

    public double turn() {
        return Math.toRadians(trailHeading.turn(settings.decimal("modern-heading-turn-limit") / 20.0) + 90);
    }

    public void restoreFollowed(double blocks) {
        if (!Double.isFinite(blocks) || blocks < 0) throw new IllegalArgumentException("Invalid followed distance");
        followed = blocks;
    }

    public HunterFollowerState snapshot(long now) {
        return new HunterFollowerState(trailHeading.steady(), trailHeading.wanted(), List.copyOf(headingHistory),
            arrival, returning, escaping,
            escapes, approach, approachStart == null ? null : HunterCheckPoint.at(approachStart.position()),
            approachStart == null ? null : approachStart.heading(), spent == null ? null : HunterCheckPoint.at(spent),
            Double.isNaN(followX) ? null : followX,
            Double.isNaN(followZ) ? null : followZ, followTick, now, viewInput, observedCell, observedTick,
            turn == null ? null : HunterCheckPoint.at(turn), view == null ? null : view.branchId());
    }


    public static HunterModernTrail restore(HunterSettings settings, HunterFollowerState state, double followed, long shift,
                                            HunterRouteRuntime runtime, HunterNavigation navigation, HunterPlayerView player,
                                            WorldReader world, HunterRouteSession session) {
        HunterModernTrail trail = new HunterModernTrail(settings, 0, state.arrival(), runtime, navigation, player, world, session);
        trail.trailHeading.restore(state.steady(), state.wanted());
        trail.reference = state.steady();
        trail.headingHistory.addAll(state.headingHistory());
        trail.returning = state.returning();
        trail.escaping = state.escaping();
        trail.escapes = state.escapes();
        trail.approach = state.approach();
        trail.approachStart = state.approachStart() == null ? null : new ApproachStart(state.approachStart().block(), state.approachHeading());
        trail.spent = state.spent() == null ? null : state.spent().block();
        trail.turn = state.turn() == null ? null : state.turn().block();
        trail.followX = state.followX() == null ? Double.NaN : state.followX();
        trail.followZ = state.followZ() == null ? Double.NaN : state.followZ();
        trail.followTick = state.followTick() < 0 ? -1 : Math.max(0, state.followTick() + shift);
        trail.restoreFollowed(followed);
        return trail;
    }

    public void resumeView(HunterFollowerState state, long shift, HunterGrid grid, HunterDimension dimension,
                    HunterTuning tuning) {
        if (grid == null || state.view() == null || state.observedCell() == null) return;
        grid.trailMap().resume(state.branchId(), state.observedCell(), steadyHeading());
        HunterViewInput resumed = state.view();
        view = view(grid, dimension, resumed);
        viewInput = resumed;
        observedCell = state.observedCell();
        observedTick = state.observedTick() + shift;
    }

    public void beginReturn() {
        resetUnseen();
        if (!returning) escapes++;
        returning = true;
    }

    public void finishReturn(BlockPos position) {
        if (approachStart == null) throw new IllegalStateException("Missing approach return point");
        resetHeading(Math.toDegrees(approachStart.heading()) - 90);
        approach = 0;
        approachStart = null;
        returning = false;
        escaping = true;
        spent = position;
        turn = position;
        view = null;
        viewInput = null;
        observedCell = null;
        observedTick = -20;
        headingHistory.clear();
        headingHistory.addLast(steadyHeading());
        followX = Double.NaN;
        followZ = Double.NaN;
        followTick = -1;
    }

    private void forgetSpentIfFar(TickContext ctx, int radius) {
        if (spent == null) return;
        double distance = Math.hypot(ctx.sensors().x() - spent.getX(), ctx.sensors().z() - spent.getZ());
        if (distance > settings.integer("modern-probe-chunks") * 16.0 + radius * 16.0) spent = null;
    }

    public record ApproachStart(BlockPos position, double heading) {
        public ApproachStart {
            if (position == null || !Double.isFinite(heading)) throw new IllegalArgumentException("Invalid approach start");
        }
    }
}
