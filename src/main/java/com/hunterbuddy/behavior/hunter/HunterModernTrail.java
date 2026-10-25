package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.util.TrailHeading;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterModernTrail {
    private static final int HEADING_DELAY_TICKS = 40;
    private static final int MAX_ESCAPES = 3;
    private static final int UNSEEN_WAIT_TICKS = 60;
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

    public HunterModernTrail(HunterSettings settings, double direction) {
        this(settings, direction, false);
    }

    public HunterModernTrail(HunterSettings settings, double direction, boolean arrival) {
        this.settings = settings;
        this.arrival = arrival;
        trailHeading.reset(Math.toDegrees(direction) - 90);
    }

    public void noteHistory(HunterViewHistory next) { history = next; }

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
        if (view.chosen() != null) previousChoice = view.chosen().heading();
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
                settings.integer("modern-highway-corridor"), Math.max(settings.integer("modern-visited-chunks"), reach), history,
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
        viewInput = state.view();
        observedCell = state.observedCell();
        observedTick = state.observedTick() + shift;
    }

    void beginReturn() {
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
