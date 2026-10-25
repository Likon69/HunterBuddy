package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.WorldReader;
import com.hunterbuddy.util.TrailHeading;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

public final class HunterModernTrail {
    private static final int HEADING_DELAY_TICKS = 40;
    private static final int MAX_ESCAPES = 3;
    private static final int UNSEEN_WAIT_TICKS = 60;
    private static final int MAX_UNSEEN_ADVANCE_CHUNKS = 4;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int CHUNK_CENTER = BLOCKS_PER_CHUNK / 2;
    private static final int MAX_UNSEEN_ADVANCE_BLOCKS = MAX_UNSEEN_ADVANCE_CHUNKS * BLOCKS_PER_CHUNK;
    private HunterViewEnd lastFollowedEnd;
    private HunterViewEnd unseenEnd;
    private BlockPos unseenTarget;
    private HunterGroundPoint advanceFrom;
    private long advanceStartedAt = -1;
    private long unseenSince = -1;
    private final HunterSettings settings;
    private final TrailHeading trailHeading = new TrailHeading();
    private final Deque<Double> headingHistory = new ArrayDeque<>();
    private boolean arrival;
    private boolean returning;
    private boolean escaping;
    private HunterVisibleTrail view;
    private HunterViewInput viewInput;
    private HunterViewHistory history = HunterViewHistory.NONE;
    private HunterModernTrail.ApproachStart approachStart;
    private BlockPos spent;
    private BlockPos turn;
    private Long observedCell;
    private long observedTick = -20;
    private double previousChoice = Double.NaN;
    private double followed;
    private double approach;
    private double followX = Double.NaN;
    private double followZ = Double.NaN;
    private long followTick = -1;
    private int escapes;
    private int reach;
    private WorldReader world;

    public HunterModernTrail(HunterSettings settings, double direction) {
        this(settings, direction, false);
    }

    public HunterModernTrail(HunterSettings settings, double direction, boolean arrival) {
        this.settings = settings;
        this.arrival = arrival;
        trailHeading.reset(Math.toDegrees(direction) - 90);
    }

    public void noteHistory(HunterViewHistory next) { history = next; }
    void world(WorldReader reader) { world = reader; }

    public boolean observe(TickContext ctx, HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                           int radius, HunterTuning tuning) {
        if (returning) return false;
        forgetSpentIfFar(ctx, radius);
        long cell = HunterCell.key(ctx.sensors().feetX() >> 4, ctx.sensors().feetZ() >> 4);
        if (view != null && observedCell != null && observedCell == cell && ctx.tick() - observedTick < 20) return false;
        reach = corridorReach(grid, dimension, navigation, cell);
        HunterViewInput input = new HunterViewInput(ctx.sensors().x(), ctx.sensors().z(), steadyHeading(), radius, arrival,
            escaping || spent != null, false, Double.isNaN(previousChoice) ? null : previousChoice);
        HunterVisibleTrail forward = view(grid, dimension, navigation, tuning, input);
        followLoadedProbe(forward, navigation, grid, ctx.sensors());
        if (forward.waitingUnseenAhead()) {
            if (unseenSince < 0) unseenSince = ctx.tick();
            if (ctx.tick() - unseenSince >= UNSEEN_WAIT_TICKS) forward.followVisibleContinuation(settings.integer("modern-follow-chunks"));
        } else unseenSince = -1;
        view = forward;
        viewInput = input;
        if (forward.lost() && !arrival && !forward.waitingUnseenAhead()) {
            HunterViewInput aroundInput = new HunterViewInput(input.x(), input.z(), input.heading(), radius, false, input.strict(), true,
                input.previousChoice());
            HunterVisibleTrail around = view(grid, dimension, navigation, tuning, aroundInput);
            if (!around.lost()) {
                view = around;
                viewInput = aroundInput;
            }
        }
        if (view.chosen() != null) {
            previousChoice = view.chosen().heading();
            resetUnseen();
            lastFollowedEnd = view.followedEnd();
        }
        if (arrival && view.chosen() != null) {
            trailHeading.reset(Math.toDegrees(view.chosen().heading()) - 90);
            arrival = false;
        }
        if (!view.lost()) {
            escaping = false;
            if (view.around()) {
                double wanted = Double.isFinite(view.averageHeading()) ? view.averageHeading() : view.chosen().heading();
                setWanted(wanted);
            } else if (Double.isFinite(view.averageHeading())) {
                double wanted = wantedHeading();
                double difference = Math.IEEEremainder(view.averageHeading() - wanted, 2 * Math.PI);
                setWanted(wanted + settings.decimal("modern-heading-smoothing") * difference);
            }
        }
        observedCell = cell;
        observedTick = ctx.tick();
        return true;
    }

    private HunterVisibleTrail view(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, HunterTuning tuning,
                                    HunterViewInput input) {
        return new HunterVisibleTrail(grid, dimension, navigation, input.x(), input.z(), input.heading(), input.radius(), tuning,
            settings.integer("modern-follow-chunks"), settings.integer("modern-memory-chunks"), input.arrival(),
            new HunterViewRules(input.strict(), input.around(), input.previousChoice() == null ? Double.NaN : input.previousChoice(),
                settings.integer("modern-highway-corridor"), Math.max(settings.integer("modern-visited-chunks"), reach),
                history.withEnd(lastFollowedEnd == null ? history.lastEnd() : lastFollowedEnd),
                settings.decimal("highway-relevance-blocks")));
    }

    private int corridorReach(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation, long cell) {
        ChunkEra era = navigation.era(grid, dimension, HunterCell.x(cell), HunterCell.z(cell));
        int maxReach = settings.integer("modern-corridor-reach");
        if (!era.trail()) return 0;
        double width = HunterLineFit.span(cell, steadyHeading(), new HunterLineFit.SpanQuery(
            key -> navigation.era(grid, dimension, HunterCell.x(key), HunterCell.z(key)), era, key -> false, settings.integer("stop-max-length"), maxReach * 2));
        return width == 0 ? 0 : Math.min(maxReach, (int) Math.ceil(width / 2) + 1);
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
        followed += step;
        followX = x;
        followZ = z;
        followTick = ctx.tick();
        headingHistory.addLast(steadyHeading());
        while (headingHistory.size() > HEADING_DELAY_TICKS) headingHistory.removeFirst();
    }

    boolean unseenProbesUnloaded(WorldReader world) {
        return view != null && view.unseenProbes().stream().anyMatch(cell ->
            !world.loaded(new BlockPos(HunterCell.x(cell) * BLOCKS_PER_CHUNK + CHUNK_CENTER, world.feet().getY(),
                HunterCell.z(cell) * BLOCKS_PER_CHUNK + CHUNK_CENTER)));
    }

    boolean unseenProbesPending(WorldReader world) {
        return unseenProbesUnloaded(world) || view != null && view.unseenAhead();
    }

    boolean probesConfirmed(HunterRoute route) {
        return view != null && view.chosen() == null && !view.endAtBorder() && !view.hasVisibleContinuation() && !view.unseenProbes().isEmpty()
            && !unseenProbesPending(route.world) && view.unseenProbes().stream().noneMatch(cell ->
                route.navigation.era(route.runtime.regions().grid(), route.dimension(), HunterCell.x(cell), HunterCell.z(cell)).trail());
    }

    private void followLoadedProbe(HunterVisibleTrail forward, HunterNavigation navigation, HunterGrid grid, Sensors sensors) {
        if (!forward.lost() || forward.hasVisibleContinuation()) return;
        for (long cell : forward.unseenProbes()) {
            BlockPos point = new BlockPos(HunterCell.x(cell) * BLOCKS_PER_CHUNK + CHUNK_CENTER, sensors.feetY(),
                HunterCell.z(cell) * BLOCKS_PER_CHUNK + CHUNK_CENTER);
            if (world != null && world.loaded(point)
                && navigation.era(grid, HunterDimension.from(sensors.dimensionKey()), HunterCell.x(cell), HunterCell.z(cell)).trail()) {
                forward.followLoadedProbe(cell);
                resetUnseen();
                return;
            }
        }
    }

    boolean unseenAdvanceDue(HunterRoute route) {
        return !returning && view != null && !view.hasVisibleContinuation() && !unseenCorridor(route)
            && (unseenAdvanceComplete(route.player.x(), route.player.z()) || unseenAdvanceExpired(route.clockTick())
                || unseenProbesPending(route.world) && (unseenTarget != null || view.lost() || view.endCause() == HunterEndCause.OFF_TRAIL));
    }

    boolean unseenCorridor(HunterRoute route) {
        if (view != null && view.endCause() == HunterEndCause.CORRIDOR) return true;
        if (unseenTarget == null && !unseenProbesPending(route.world)) return false;
        HunterViewEnd origin = advanceOrigin(route.lastKnown);
        HunterGroundPoint from = advanceFrom == null ? endPoint(origin) : advanceFrom;
        BlockPos target = unseenTarget == null ? advancePoint(from, origin.direction(), MAX_UNSEEN_ADVANCE_BLOCKS, route.player.feet().getY()) : unseenTarget;
        return route.highways.distance(route.dimension(), target.getX(), target.getZ()) <= settings.integer("modern-highway-corridor");
    }

    private HunterViewEnd advanceOrigin(long fallback) {
        if (lastFollowedEnd != null) return lastFollowedEnd;
        if (history.lastEnd() != null) return history.lastEnd();
        return view != null && view.end() != null ? view.end() : new HunterViewEnd(fallback,
            Double.isFinite(previousChoice) ? previousChoice : steadyHeading());
    }

    HunterViewEnd unseenOrigin(long fallback) { return unseenEnd == null ? advanceOrigin(fallback) : unseenEnd; }
    void resumeUnseenEnd(HunterViewEnd end) { lastFollowedEnd = end; }

    private static HunterGroundPoint endPoint(HunterViewEnd end) {
        return new HunterGroundPoint(HunterCell.x(end.cap()) * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER,
            HunterCell.z(end.cap()) * (double) BLOCKS_PER_CHUNK + CHUNK_CENTER);
    }

    void noteVisibleFollow() {
        if (view == null || view.lost()) return;
        if (view.chosen() != null) {
            resetUnseen();
            lastFollowedEnd = view.followedEnd();
        } else if (lastFollowedEnd == null) lastFollowedEnd = view.end();
    }

    private void resetUnseen() {
        lastFollowedEnd = null;
        unseenEnd = null;
        unseenTarget = null;
        advanceFrom = null;
        advanceStartedAt = -1;
    }

    BlockPos advanceUnseen(Sensors sensors, long fallback, long tick, Consumer<String> log) {
        if (unseenTarget != null) return unseenTarget;
        if (unseenEnd == null) unseenEnd = advanceOrigin(fallback);
        advanceFrom = endPoint(unseenEnd);
        advanceStartedAt = tick;
        trailHeading.reset(Math.toDegrees(unseenEnd.direction()) - 90);
        unseenTarget = advancePoint(advanceFrom, unseenEnd.direction(), MAX_UNSEEN_ADVANCE_BLOCKS, sensors.feetY());
        log.accept("UNSEEN_ADVANCE from=" + sensors.feetX() + "," + sensors.feetZ()
            + " cap=" + Math.toDegrees(unseenEnd.direction()) + " trailDir=" + Math.toDegrees(unseenEnd.direction())
            + " chunks=" + MAX_UNSEEN_ADVANCE_CHUNKS
            + " lastTrail=" + HunterCell.x(unseenEnd.cap()) + "," + HunterCell.z(unseenEnd.cap())
            + " beyondEnd=" + beyondEnd(sensors.x(), sensors.z()));
        return unseenTarget;
    }

    double unseenHeading() { return unseenEnd.direction(); }

    boolean unseenAdvanceExpired(long tick) {
        return advanceStartedAt >= 0 && tick - advanceStartedAt >= HunterAdvanceUnseenTrail.ADVANCE_TICKS - 1;
    }

    boolean unseenAdvanceComplete(double x, double z) {
        HunterViewEnd end = unseenEnd == null ? lastFollowedEnd : unseenEnd;
        if (end == null) return false;
        HunterGroundPoint origin = endPoint(end);
        double dx = x - origin.x();
        double dz = z - origin.z();
        double along = dx * Math.cos(end.direction()) + dz * Math.sin(end.direction());
        return along >= MAX_UNSEEN_ADVANCE_BLOCKS || along >= 0 && Math.hypot(dx, dz) >= MAX_UNSEEN_ADVANCE_BLOCKS;
    }

    private double beyondEnd(double x, double z) {
        HunterGroundPoint origin = endPoint(unseenEnd);
        return ((x - origin.x()) * Math.cos(unseenEnd.direction()) + (z - origin.z()) * Math.sin(unseenEnd.direction())) / BLOCKS_PER_CHUNK;
    }

    boolean unseenAllowed(HunterRoute route, int x, int z) {
        if (unseenTarget == null || unseenCorridor(route)) return false;
        double reach = Math.max(route.trailFlightDistance(), settings.decimal("native-min-carrot"));
        HunterGroundPoint current = new HunterGroundPoint(route.player.x(), route.player.z());
        return unseenLineContains(advanceFrom, x, z, MAX_UNSEEN_ADVANCE_BLOCKS) || unseenLineContains(current, x, z, reach);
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

    public HunterVisibleTrail view() { return view; }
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
    public double previousChoice() { return previousChoice; }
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

    Map<String, Object> perceptionState(long now) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("follower", snapshot(now));
        data.put("steady", steadyHeading());
        data.put("previousChoice", Double.isFinite(previousChoice) ? previousChoice : null);
        data.put("lastFollowedEnd", lastFollowedEnd);
        data.put("unseenEnd", unseenEnd);
        data.put("advanceFrom", advanceFrom);
        data.put("advanceStartedAt", advanceStartedAt);
        data.put("unseenSince", unseenSince);
        data.put("followed", followed);
        data.put("reach", reach);
        return data;
    }

    public HunterFollowerState snapshot(long now) {
        return new HunterFollowerState(trailHeading.steady(), trailHeading.wanted(), List.copyOf(headingHistory),
            arrival, returning, escaping,
            escapes, approach, approachStart == null ? null : HunterCheckPoint.at(approachStart.position()),
            approachStart == null ? null : approachStart.heading(), spent == null ? null : HunterCheckPoint.at(spent),
            Double.isNaN(previousChoice) ? null : previousChoice, Double.isNaN(followX) ? null : followX,
            Double.isNaN(followZ) ? null : followZ, followTick, now, viewInput, observedCell, observedTick,
            turn == null ? null : HunterCheckPoint.at(turn));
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
        trail.previousChoice = state.previousChoice() == null ? Double.NaN : state.previousChoice();
        trail.followX = state.followX() == null ? Double.NaN : state.followX();
        trail.followZ = state.followZ() == null ? Double.NaN : state.followZ();
        trail.followTick = state.followTick() < 0 ? -1 : Math.max(0, state.followTick() + shift);
        trail.restoreFollowed(followed);
        return trail;
    }

    void resumeView(HunterFollowerState state, long shift, HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                    HunterTuning tuning) {
        if (grid == null || state.view() == null || state.observedCell() == null) return;
        view = view(grid, dimension, navigation, tuning, state.view());
        if (view.end() != null) lastFollowedEnd = view.end();
        viewInput = state.view();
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
        previousChoice = Double.NaN;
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
