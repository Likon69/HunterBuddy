package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterNoteLeafRefusal;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterNoteStageRecovery;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirEquipment;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirStopSite;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAnchorDropScope;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterNoteSteadyAnchor;
import com.hunterbuddy.behavior.hunter.flight.following.HunterGlideClock;
import com.hunterbuddy.behavior.hunter.flight.following.HunterRestartGlideClock;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.timing.Delay;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.flight.SteadyFlight;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterTreeKit {
    static final int TICKS_PER_SECOND = 20;
    private static final int SERVICE_WAIT_TICKS = Integer.MAX_VALUE;

    private HunterTreeKit() {}

    public static int ticks(int seconds) { return seconds * TICKS_PER_SECOND; }

    public static int stageTicks(HunterRoute route) { return ticks(route.settings().integer("portal-stage-seconds")); }

    public static int regearTicks(HunterRoute route) { return ticks(route.settings().integer("regear-seconds")); }

    public static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }

    public static Node fallback(String label, Node branch, Node leaf) {
        return new Selector("fallback(" + label + ")", new RecordFailure(HunterRunState.failureKey(), new HunterNoteStageRecovery(label, branch)), new HunterNoteLeafRefusal(label, leaf));
    }

    public static Node service(String name, Guard work) {
        return new ReactiveSelector(name, work,
            guard("wait-until-" + name + "-eligible", () -> true, new Delay(SERVICE_WAIT_TICKS)));
    }

    public static Node checkFallback(String stage, Node branch, Node leaf) {
        return new Selector("fallback(" + stage + ")", new RecordFailure(HunterCheckContext.failureKey(), branch), leaf);
    }

    public static FlightPlan flightPlan(HunterRoute route, Supplier<BlockPos> destination) {
        FlightPlan plan = new FlightPlan(destination, route.player()::feet, false, route.world(), route.baritone(), route.outputs());
        plan.pilot().retainPilotClaim();
        plan.pilot().forbidLaunchPillar();
        plan.allowFullInventory();
        plan.flightItemSlot(HunterAirEquipment.CHESTPLATE.slot());
        return plan;
    }

    public static Node steadyFlight(HunterRoute route, Node waiting) {
        return steadyFlight(route, waiting, () -> false);
    }

    public static Node steadyFlight(HunterRoute route, Node waiting, BooleanSupplier keepGliding) {
        HunterGlideClock clock = new HunterGlideClock(route.settings().integer("steady-flight-max-ticks"));
        return new Sequence("glide-budgeted-step", new HunterRestartGlideClock(clock), new ReactiveSelector("steady-glide-or-anchor",
            new Guard(steadyGlideOverBudget(clock, keepGliding), anchorThenResume(route, waiting.name(), clock))
                .stayWhile(new Condition("until-anchored", sensors -> true)),
            guard("hold-glide", () -> true, heldGlide(route, waiting))));
    }

    public static Condition steadyGlideOverBudget(HunterGlideClock clock, BooleanSupplier keepGliding) {
        return new Condition("steady-glide-over-budget", sensors -> !keepGliding.getAsBoolean() && clock.exceeded(sensors));
    }

    public static Node heldGlide(HunterRoute route, Node waiting) {
        FlightPlan hold = flightPlan(route, route.player()::feet);
        hold.pilot().useEquipmentJournal(route.journal());
        return new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new SteadyFlight(hold, waiting));
    }

    private static Node anchorThenResume(HunterRoute route, String stage, HunterGlideClock clock) {
        return new Sequence("anchor-then-resume-step", new HunterNoteSteadyAnchor(route, stage, clock),
            new Selector("anchor-or-keep-gliding",
                new RecordFailure(HunterRunState.failureKey(), new Deferred("anchor-long-glide", () -> anchorGliding(route))),
                new Sequence("anchor-refused-glide-resumes",
                    new InventoryMilestone("log-anchor-refused", ctx -> route.runtime().log("STEADY_ANCHOR_REFUSED stage=" + stage + " reason=" + route.runState().failure(ctx))),
                    new HunterRestartGlideClock(clock), new Fail(FailureCode.NO_OPTION, "anchor refused: the glide resumes"))),
            new Fail(FailureCode.NO_OPTION, "step resumes standing after the air anchor"));
    }

    private static Node anchorGliding(HunterRoute route) {
        HunterDropFlight drop = route.flightRecovery().steadyAnchorDrop();
        return new HunterAnchorDropScope(drop, anchorGliding(route, drop));
    }

    static Node anchorGliding(HunterRoute route, HunterDropFlight drop) {
        HunterAirStopSite here = new HunterAirStopSite(route, route.world()::feet);
        return new Sequence("anchor-gliding-bot", new Condition("gliding", sensors -> !route.runState().areaEnded() && sensors.gliding()),
            HunterAirAnchorTree.build(route, drop, here));
    }

    static Node anchorIfGliding(HunterRoute route) {
        return new Selector("anchor-in-air-if-gliding", anchorGliding(route), new Succeed());
    }

    public static Node recoverThen(String name, Node recovery, Node next) {
        return new Sequence(name, recovery, next);
    }
}
