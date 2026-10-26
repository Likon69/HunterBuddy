package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.WorldReader;
import com.hunterbuddy.util.TrailHeading;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterModernTrail {
    private static final int HEADING_DELAY_TICKS = 40;
    private static final int MAX_ESCAPES = 3;
    private static final int OBSERVATION_TICKS = 20;
    private static final int TIP_WAIT_TICKS = 60;
    private static final int ADVANCE_TICKS = 600;
    private static final int MAX_ADVANCE_RESTARTS = 1;
    private static final int ARRIVAL_CLEARANCE_BLOCKS = 16;
    private static final int GOAL_ROUNDING_BLOCKS = 1;
    private static final int MAX_UNSEEN_ADVANCE_CHUNKS = 4;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int CHUNK_CENTER = BLOCKS_PER_CHUNK / 2;
    private static final int MAX_UNSEEN_ADVANCE_BLOCKS = MAX_UNSEEN_ADVANCE_CHUNKS * BLOCKS_PER_CHUNK;
    private HunterViewEnd unseenEnd;
    private BlockPos unseenTarget;
    private HunterGroundPoint advanceFrom;
    private int advanceFlown;
    private int advanceRestarts;
    private final HunterSettings settings;
    private final TrailHeading trailHeading = new TrailHeading();
    private final Deque<Double> headingHistory = new ArrayDeque<>();
    private boolean arrival;
    private boolean returning;
    private boolean escaping;
    private HunterMapView view;
    private HunterViewInput viewInput;
    private HunterRoute route;
    private HunterModernTrail.ApproachStart approachStart;
    private BlockPos spent;
    private BlockPos turn;
    private Long observedCell;
    private long observedTick = -20;
    private double followed;
    private double approach;
    private double followX = Double.NaN;
    private double followZ = Double.NaN;
    private long followTick = -1;
    private int escapes;
    private int waitingFlown;
    private long flownTick = -1;
    private HunterViewEnd waitingEnd;
    private long gainTick = -1;
    private long followedGainTick = -1;
    private double gained;
    private final HunterPredictionAdvance predictionAdvance = new HunterPredictionAdvance();
    private boolean predictionLimit;

    public HunterModernTrail(HunterSettings settings, double direction) {
        this(settings, direction, false);
    }

    public HunterModernTrail(HunterSettings settings, double direction, boolean arrival) {
        this.settings = settings;
        this.arrival = arrival;
        trailHeading.reset(Math.toDegrees(direction) - 90);
    }

    void route(HunterRoute route) { this.route = route; }

    public boolean observe(TickContext ctx, HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                           int radius, HunterTuning tuning) {
        if (returning || grid == null) return false;
        noteMapProgress(ctx, grid);
        noteUninterruptedTick(ctx);
        predictionLimit = predictionAdvance.exhausted(ctx.sensors());
        long cell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        if (view != null && observedCell != null && observedCell == cell && ctx.tick() - observedTick < OBSERVATION_TICKS) return false;
        forgetSpentIfFar(ctx, radius);
        grid.trailMap.logger(route == null ? line -> {} : route.runtime::log);
        if (route != null && grid.trailMap.engaged() == null) route.retrySeed();
        viewInput = new HunterViewInput(ctx.sensors().x(), ctx.sensors().z(), steadyHeading(), radius);
        view = view(grid, dimension, navigation, viewInput);
        if (Double.isFinite(view.averageHeading())) {
            if (arrival) trailHeading.reset(Math.toDegrees(view.averageHeading()) - 90);
            else setWanted(view.averageHeading());
        }
        if (!view.lost()) { arrival = false; escaping = false; }
        observedCell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        observedTick = ctx.tick();
        if (route != null) route.runtime.prioritizeTrailEnd(view.cap() != null ? view.cap() : cell);
        predictionLimit = predictionAdvance.exhausted(ctx.sensors());
        updateWaiting();
        return true;
    }

    private HunterMapView view(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, HunterViewInput input) {
        return new HunterMapView(new HunterMapView.Input(grid, dimension, navigation, new HunterGroundPoint(input.x() / 16, input.z() / 16)),
            new HunterMapView.Policy(steadyHeading(), settings.integer("modern-follow-chunks"),
                new HunterTrailExclusions(dimension, settings.integer("modern-highway-corridor"), settings.decimal("highway-relevance-blocks"),
                    cell -> route != null && route.userPortalCell(cell))));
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

    boolean unseenProbesUnloaded(WorldReader world) { return view != null && view.unseenAhead(); }
    boolean unseenProbesPending(WorldReader world) { return view != null && view.unseenAhead(); }
    boolean probesConfirmed(HunterRoute route) { return view != null && view.closed(); }

    private void noteMapProgress(TickContext ctx, HunterGrid grid) {
        if (gainTick == ctx.tick()) return;
        gainTick = ctx.tick();
        gained = grid.trailMap.project(new HunterGroundPoint(ctx.sensors().x() / BLOCKS_PER_CHUNK, ctx.sensors().z() / BLOCKS_PER_CHUNK));
        HunterTrailMap.Branch branch = grid.trailMap.branch(grid.trailMap.engaged());
        if (branch != null && gained > 0) {
            HunterRegion region = grid.regions.get(branch.owner());
            if (region != null) region.revision++;
        }
    }

    double gain(long tick) { return tick == gainTick ? gained : 0; }

    private void noteUninterruptedTick(TickContext ctx) {
        if (flownTick == ctx.tick()) return;
        flownTick = ctx.tick();
        Sensors sensors = ctx.sensors();
        if (sensors.combatTarget() || sensors.eating()) return;
        if (unseenTarget != null) advanceFlown++;
        if (waiting()) waitingFlown++;
    }

    private boolean waiting() { return view != null && view.state() == HunterMapView.EndState.WAIT; }

    private void updateWaiting() {
        HunterViewEnd end = waiting() ? view.end() : null;
        if (!waiting() || !java.util.Objects.equals(waitingEnd, end)) waitingFlown = 0;
        waitingEnd = end;
    }

    boolean unseenAdvanceDue(HunterRoute route) {
        if (returning || !waiting() || view.branchId() == null || unseenCorridor(route)) return false;
        return unseenTarget != null || predictionLimit || waitingFlown >= TIP_WAIT_TICKS;
    }

    boolean unseenCorridor(HunterRoute route) {
        if (view != null && view.endCause() == HunterEndCause.CORRIDOR) return true;
        if (unseenTarget == null && !unseenProbesPending(route.world)) return false;
        HunterViewEnd origin = advanceOrigin(route.lastKnown);
        long end = route.navigation.ahead(origin.cap(), origin.direction(), MAX_UNSEEN_ADVANCE_CHUNKS);
        List<Long> prediction = HunterTopology.interpolate(origin.cap(), end);
        HunterTrailExclusions exclusions = route.trailExclusions();
        return exclusions.permitted(prediction).size() != prediction.size();
    }

    private HunterViewEnd advanceOrigin(Long fallback) {
        if (view != null && view.end() != null) return view.end();
        long cell = fallback != null ? fallback : viewInput != null
            ? HunterCell.key((int) Math.floor(viewInput.x() / BLOCKS_PER_CHUNK), (int) Math.floor(viewInput.z() / BLOCKS_PER_CHUNK))
            : HunterCell.key(route.x(), route.z());
        return new HunterViewEnd(cell, steadyHeading());
    }

    HunterViewEnd unseenOrigin(Long fallback) { return unseenEnd == null ? advanceOrigin(fallback) : unseenEnd; }
    void resumeUnseenEnd(HunterViewEnd end) { unseenEnd = end; }

    private static HunterGroundPoint endPoint(HunterViewEnd end) {
        return new HunterGroundPoint(HunterCell.x(end.cap()) * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER,
            HunterCell.z(end.cap()) * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER);
    }

    void noteVisibleFollow() {
        if (view != null && view.hasVisibleContinuation()) resetUnseen();
    }

    private void resetUnseen() {
        unseenEnd = null;
        unseenTarget = null;
        advanceFrom = null;
        advanceFlown = 0;
        advanceRestarts = 0;
        predictionAdvance.reset();
        predictionLimit = false;
    }

    BlockPos advanceUnseen(Sensors sensors, Long fallback, Consumer<String> log) {
        if (unseenTarget != null) return unseenTarget;
        if (unseenEnd == null) unseenEnd = advanceOrigin(fallback);
        advanceFrom = advanceStart(sensors);
        predictionAdvance.begin(unseenEnd, advanceFrom);
        predictionLimit = false;
        advanceFlown = 0;
        trailHeading.reset(Math.toDegrees(unseenEnd.direction()) - 90);
        unseenTarget = advancePoint(advanceFrom, unseenEnd.direction(), advanceReach(), sensors.feetY());
        log.accept("UNSEEN_ADVANCE from=" + sensors.feetX() + "," + sensors.feetZ()
            + " cap=" + Math.toDegrees(unseenEnd.direction()) + " trailDir=" + Math.toDegrees(unseenEnd.direction())
            + " chunks=" + MAX_UNSEEN_ADVANCE_CHUNKS
            + " lastTrail=" + HunterCell.x(unseenEnd.cap()) + "," + HunterCell.z(unseenEnd.cap())
            + " beyondEnd=" + beyondEnd(sensors.x(), sensors.z()));
        return unseenTarget;
    }

    boolean advancingUnseen() { return unseenTarget != null; }

    boolean unseenAdvanceLimit(Sensors sensors) { return unseenTarget != null && predictionAdvance.exhausted(sensors); }

    void refresh() { observedTick = -OBSERVATION_TICKS; }

    boolean canDeferUnseen(Sensors sensors) { return unseenAdvanceLimit(sensors) && view != null && view.branchId() != null && !view.trailAhead(); }

    double unseenHeading() { return unseenEnd.direction(); }

    boolean unseenAdvanceExpired() { return advanceFlown >= ADVANCE_TICKS; }

    boolean restartAdvance() {
        if (advanceRestarts >= MAX_ADVANCE_RESTARTS) return false;
        advanceRestarts++;
        unseenTarget = null;
        advanceFlown = 0;
        return true;
    }

    private HunterGroundPoint advanceStart(Sensors sensors) {
        HunterGroundPoint tip = endPoint(unseenEnd);
        double cosine = Math.cos(unseenEnd.direction());
        double sine = Math.sin(unseenEnd.direction());
        double along = Math.max(0, (sensors.x() - tip.x()) * cosine + (sensors.z() - tip.z()) * sine);
        return new HunterGroundPoint(tip.x() + cosine * along, tip.z() + sine * along);
    }

    private double advanceReach() {
        return Math.max(MAX_UNSEEN_ADVANCE_BLOCKS, settings.decimal("air-arrival-blocks") + ARRIVAL_CLEARANCE_BLOCKS + GOAL_ROUNDING_BLOCKS);
    }

    private double beyondEnd(double x, double z) {
        HunterGroundPoint origin = endPoint(unseenEnd);
        return ((x - origin.x()) * Math.cos(unseenEnd.direction()) + (z - origin.z()) * Math.sin(unseenEnd.direction())) / BLOCKS_PER_CHUNK;
    }

    boolean unseenAllowed(HunterRoute route, int x, int z) {
        if (unseenTarget == null || unseenCorridor(route)) return false;
        return unseenLineContains(advanceFrom, x, z, advanceReach());
    }

    private boolean unseenLineContains(HunterGroundPoint from, int x, int z, double reach) {
        double cosine = Math.cos(unseenEnd.direction());
        double sine = Math.sin(unseenEnd.direction());
        double dx = x * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER - from.x();
        double dz = z * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER - from.z();
        double padding = (Math.abs(cosine) + Math.abs(sine)) * CHUNK_CENTER;
        double along = dx * cosine + dz * sine;
        return Math.abs(-dx * sine + dz * cosine) <= padding && along >= -padding && along <= reach + padding;
    }

    private static BlockPos advancePoint(HunterGroundPoint from, double direction, double blocks, int y) {
        return BlockPos.ofFloored(from.x() + Math.cos(direction) * blocks, y, from.z() + Math.sin(direction) * blocks);
    }

    public HunterMapView view() { return view; }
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

    public static HunterModernTrail restore(HunterSettings settings, HunterFollowerState state, double followed, long shift) {
        HunterModernTrail trail = new HunterModernTrail(settings, 0, state.arrival());
        trail.trailHeading.restore(state.steady(), state.wanted());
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

    void resumeView(HunterFollowerState state, long shift, HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                    HunterTuning tuning) {
        if (grid == null || state.view() == null || state.observedCell() == null) return;
        grid.trailMap.resume(state.branchId(), state.observedCell(), steadyHeading());
        HunterViewInput resumed = state.view();
        view = view(grid, dimension, navigation, resumed);
        viewInput = resumed;
        observedCell = state.observedCell();
        observedTick = state.observedTick() + shift;
    }

    void beginReturn() {
        resetUnseen();
        if (!returning) escapes++;
        returning = true;
    }

    void finishReturn(BlockPos position) {
        if (approachStart == null) throw new IllegalStateException("Missing approach return point");
        trailHeading.reset(Math.toDegrees(approachStart.heading()) - 90);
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

    private double wantedHeading() { return Math.toRadians(trailHeading.wanted() + 90); }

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
