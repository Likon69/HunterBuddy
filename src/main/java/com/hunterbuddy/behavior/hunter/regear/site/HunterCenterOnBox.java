package com.hunterbuddy.behavior.hunter.regear.site;

import baritone.api.pathing.goals.GoalBlock;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterKeyWalk;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.resource.BaritoneIntent;
import net.minecraft.util.math.BlockPos;

public final class HunterCenterOnBox extends Action {
    public static final double DONE_DISTANCE = 0.2;
    private static final int GOAL_TICKS = 5;
    private static final int STALL_TICKS = 20;
    private static final int INITIAL_TICKS = 200;
    private static final int RECENTER_TICKS = 150;
    private final HunterRoute route;
    private final boolean initial;
    private final double startWithin;
    private BaritoneIntent intent;
    private int ticks;
    private int goalTick;

    private HunterCenterOnBox(HunterRoute route, boolean initial, double startWithin) {
        super(initial ? "center-on-box" : "recenter-on-box");
        this.route = route;
        this.initial = initial;
        this.startWithin = startWithin;
        limit(INITIAL_TICKS + 100);
    }

    static HunterCenterOnBox initial(HunterRoute route) { return new HunterCenterOnBox(route, true, DONE_DISTANCE); }

    static HunterCenterOnBox recenter(HunterRoute route, double startWithin) { return new HunterCenterOnBox(route, false, startWithin); }

    @Override
    protected void onActionStart(TickContext ctx) {
        ticks = 0;
        goalTick = -1;
        BlockPos center = route.regear().box().center();
        intent = center == null ? null : new BaritoneIntent(new GoalBlock(center.up()), false, false);
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { HunterKeyWalk.release(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegearBox box = route.regear().box();
            if (!box.known() || intent == null) return fail(FailureCode.NO_OPTION, "no regear box to center on");
            Sensors sensors = ctx.sensors();
            BlockPos center = box.center();
            if (!route.navigation().areaTargets().platform(center)) return fail(FailureCode.UNREACHABLE, "regear floor outside area");
            double dx = center.getX() + 0.5 - sensors.x();
            double dz = center.getZ() + 0.5 - sensors.z();
            double distance = Math.hypot(dx, dz);
            boolean atLevel = sensors.feetY() == center.getY() + 1;
            ticks++;
            if (atLevel && distance < (ticks == 1 ? startWithin : DONE_DISTANCE)) return centered(box);
            boolean inAir = !sensors.onGround() && !sensors.gliding();
            if (!inAir && (goalTick < 0 || ticks - goalTick <= GOAL_TICKS)) {
                if (goalTick < 0) goalTick = ticks;
                route.outputs().baritone(ctx.owner(), intent, signal -> { });
                return new Running("Baritone toward the box center distance=" + distance);
            }
            boolean baritoneActive = !inAir && (sensors.baritonePathing() || sensors.baritoneCalcInProgress());
            if (initial && !inAir && !atLevel && !baritoneActive && ticks - goalTick > STALL_TICKS) {
                box.requestForget("the box cannot be reached on foot");
                return new Running("forgetting the box that cannot be reached on foot");
            }
            if (!inAir && !baritoneActive && ticks > STALL_TICKS) HunterKeyWalk.toward(sensors, dx, dz);
            if (ticks > (initial ? INITIAL_TICKS : RECENTER_TICKS)) return initial ? settle(ctx, box, sensors, atLevel) : Success.INSTANCE;
            return new Running("centering distance=" + distance);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private NodeResult settle(TickContext ctx, HunterRegearBox box, Sensors sensors, boolean atLevel) {
        BlockPos beneath = route.world().feet().down();
        if (!box.wallsStarted() && sensors.onGround() && !sensors.inWater() && !sensors.inLava() && beneath.getY() < box.center().getY()
            && route.navigation().areaTargets().platform(beneath) && HunterRegearBox.floorFilled(route.world(), beneath) && !HunterRegearBox.lavaNear(route.world(), beneath, 0, 3)) {
            route.runtime().log("REGEAR_BOX_REANCHORED from=" + box.center().toShortString() + " to=" + beneath.toShortString());
            box.locate(beneath.toImmutable());
            route.regear().save(ctx, "box-reanchored");
            return centered(box);
        }
        if (atLevel) return centered(box);
        box.requestForget("could not get back on the box floor");
        return new Running("forgetting the box that could not be centered on");
    }

    private NodeResult centered(HunterRegearBox box) {
        if (initial) box.noteCentered();
        return Success.INSTANCE;
    }
}
