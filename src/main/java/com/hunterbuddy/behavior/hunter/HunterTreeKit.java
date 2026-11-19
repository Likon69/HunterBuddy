package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Delay;
import com.hunterbuddy.behavior.nodes.Fail;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.SteadyFlight;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterTreeKit {
    static final int TICKS_PER_SECOND = 20;
    private static final int SERVICE_WAIT_TICKS = Integer.MAX_VALUE;

    private HunterTreeKit() {}

    static int ticks(int seconds) { return seconds * TICKS_PER_SECOND; }

    static int stageTicks(HunterRoute route) { return ticks(route.settings.integer("portal-stage-seconds")); }

    static int regearTicks(HunterRoute route) { return ticks(route.settings.integer("regear-seconds")); }

    static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }

    static Node fallback(String label, Node branch, Node leaf) {
        return new Selector("fallback(" + label + ")", new RecordFailure(HunterRoute.FAILURE, branch), leaf);
    }

    static Node service(String name, Guard work) {
        return new ReactiveSelector(name, work,
            guard("wait-until-" + name + "-eligible", () -> true, new Delay(SERVICE_WAIT_TICKS)));
    }

    static Node checkFallback(String stage, Node branch, Node leaf) {
        return new Selector("fallback(" + stage + ")", new RecordFailure(HunterCheckContext.CHECK_FAILURE, branch), leaf);
    }

    static FlightPlan flightPlan(HunterRoute route, Supplier<BlockPos> destination) {
        FlightPlan plan = new FlightPlan(destination, route.player::feet, false, route.world, route.baritone, route.outputs);
        plan.pilotClaimHeld = true;
        plan.wearShortfall = route::noteWearShortfall;
        return plan;
    }

    static Node steadyFlight(HunterRoute route, Node waiting) {
        HunterGlideClock clock = new HunterGlideClock(route.settings.integer("steady-flight-max-ticks"));
        return new Sequence("glide-budgeted-step", new HunterRestartGlideClock(clock), new ReactiveSelector("steady-glide-or-anchor",
            new Guard(new Condition("steady-glide-over-budget", clock::exceeded), anchorThenResume(route, waiting.name(), clock))
                .stayWhile(new Condition("until-anchored", sensors -> true)),
            guard("hold-glide", () -> true, heldGlide(route, waiting))));
    }

    static Node heldGlide(HunterRoute route, Node waiting) {
        FlightPlan hold = flightPlan(route, route.player::feet);
        hold.equipmentJournal = route.journal;
        return new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT, new SteadyFlight(hold, waiting));
    }

    private static Node anchorThenResume(HunterRoute route, String stage, HunterGlideClock clock) {
        return new Sequence("anchor-then-resume-step", new HunterNoteSteadyAnchor(route, stage, clock), new Deferred("anchor-long-glide", () -> anchorGliding(route)),
            new Fail(FailureCode.NO_OPTION, "step resumes standing after the air anchor"));
    }

    private static Node anchorGliding(HunterRoute route) {
        return anchorGliding(route, new HunterDropFlight());
    }

    static Node anchorGliding(HunterRoute route, HunterDropFlight drop) {
        HunterAirStopSite here = new HunterAirStopSite(route, route.world::feet);
        return new Sequence("anchor-gliding-bot", new Condition("gliding", Sensors::gliding),
            HunterAirAnchorTree.build(route, drop, here));
    }

    static Node anchorIfGliding(HunterRoute route) {
        return new Selector("anchor-in-air-if-gliding", anchorGliding(route), new Succeed());
    }

    static Node recoverThen(String name, Node recovery, Node next) {
        return new Sequence(name, recovery, next);
    }
}
