package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterWatchAirFlight;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterTravelTree;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingFloorSearch;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingSite;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterRelocationTree;
import com.hunterbuddy.behavior.hunter.route.orders.HunterLandingTree;
import com.hunterbuddy.behavior.hunter.route.orders.HunterRequireLandedDry;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.Parallel;
import com.hunterbuddy.behavior.nodes.flow.ParallelPolicy;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.recovery.RestartPolicy;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class HunterRegearAirTree {
    private static final String PASSED_TARGET = "regear flight passed its target or stopped before cutting";
    private static final String NO_DROP_ON_NEXT_CELL = "no safe air drop on the next trail cell";

    private HunterRegearAirTree() {}

    static Node platformInFlight(HunterRoute route) {
        HunterRegearDropSite site = new HunterRegearDropSite(route);
        return new Timeout(HunterTreeKit.regearTicks(route),
            new RepeatUntil("regear-air-anchor-ready", route.regear()::boxKnown, HunterRegear.PLATFORM_ATTEMPTS,
                HunterTreeKit.fallback("PLATFORM_AIR", findSafeAirAnchor(route, site), retryAfterRecovery(route))));
    }

    public static Node platformOrLand(HunterRoute route) {
        return new Selector("air-platform-or-land-for-ground-regear", platformInFlight(route),
            new Sequence("land-then-regear-on-the-ground", new HunterRefuseFlyOnLanding(route), new HunterNoteAirRegearLanding(route),
                new Deferred("land-for-ground-regear", () -> landOnBoxFloorOrRelocate(route))));
    }

    private static Node landOnBoxFloorOrRelocate(HunterRoute route) {
        AtomicBoolean noBoxFloor = new AtomicBoolean();
        return new Selector("land-where-the-box-holds-or-relocate",
            landOnFloor(route, floor -> boxHoldsOn(floor, route.regear().rejectedBoxes()::contains, pos -> HunterChooseBox.nearPortal(route.world(), pos),
                pos -> HunterRegearBox.fits(route.world(), pos)), () -> noBoxFloor.set(true)),
            new Timeout(HunterTreeKit.regearTicks(route), new Sequence("no-floor-holds-the-box", new Condition("no-box-floor-in-reach", sensors -> noBoxFloor.get()),
                HunterRelocationTree.build(route, "no-box-landing"))));
    }

    static boolean boxHoldsOn(BlockPos floor, Predicate<BlockPos> rejected, Predicate<BlockPos> nearPortal, Predicate<BlockPos> fits) {
        return HunterChooseBox.firstClear(floor.down(), rejected, nearPortal, fits, () -> { }) != null;
    }

    public static Node landOnDryFloor(HunterRoute route) { return landOnFloor(route, floor -> true, () -> { }); }

    private static Node landOnFloor(HunterRoute route, Predicate<BlockPos> accepts, Runnable noFloor) {
        HunterLandingSite site = new HunterLandingSite(route, () -> true, () -> route.world().client().player.getBlockPos(), noFloor, () -> HunterLandingFloorSearch.RADIUS, accepts);
        return new Timeout(HunterTreeKit.regearTicks(route), new Sequence("land-on-a-dry-floor",
            new Condition("landing-floor-search", sensors -> site.ready(sensors) || sensors.gliding()),
            HunterLandingTree.flyDownIfGliding(route, site), new HunterRequireLandedDry(route)));
    }

    public static Node recoverDrop(HunterRoute route) {
        return HunterAirDropTree.recover(route, route.regear().drop(),
            () -> route.regear().box().center() != null ? route.regear().box().center() : route.regear().drop().anchor(), () -> null);
    }

    private static Node findSafeAirAnchor(HunterRoute route, HunterRegearDropSite site) {
        return new Sequence("find-safe-air-anchor", new Condition("flying", HunterRegearAirTree::flying), new HunterResetPlatformCause(route), platformAttemptsLeft(route),
            new HunterFlyOnWatch(route, new Selector("safe-drop-here-or-fly-on",
                new Condition("safe-trail-column", sensors -> route.regear().recovery().platformFailures() == 0 && site.cutReady(sensors)),
                flyToNextCell(route, site)).propagateFailures()),
            HunterAirAnchorTree.build(route, route.regear().drop(), site));
    }

    private static Node retryAfterRecovery(HunterRoute route) {
        return new Selector("end-on-a-safe-support-or-recover-then-retry",
            new Sequence("end-air-attempt-on-a-safe-support", new Condition("not-on-the-recorded-anchor", sensors -> !route.regear().drop().standsOnAnchor(sensors)),
                new Condition("landed-on-a-safe-support", sensors -> HunterBoxTree.dryGround(sensors) && HunterRequireLandedDry.notLanded(route, sensors) == null
                    && HunterGroundBelow.drySupportUnderfoot(route.world())),
                new HunterEndMissedDrop(route), new HunterNotePlatformFailure(route),
                new Fail(FailureCode.UNREACHABLE, "air anchor missed on a safe support: the ground regear takes over")),
            new Sequence("recover-before-regear-retry", recoverDrop(route), new HunterNotePlatformFailure(route), platformAttemptsLeft(route))).propagateFailures();
    }

    public static boolean flying(Sensors sensors) { return sensors.gliding(); }

    private static Node platformAttemptsLeft(HunterRoute route) {
        return new Condition("platform-attempts-left", sensors -> route.regear().platformAttemptsLeft());
    }

    private static Node flyToNextCell(HunterRoute route, HunterRegearDropSite site) {
        HunterAirLeg leg = new HunterAirLeg(new HunterAirApproach(route, () -> route.regear().airTarget()), new HunterWatchAirFlight(route), site::cutReady);
        return new Timeout(HunterTreeKit.stageTicks(route), new Sequence("fly-further-on-trail-before-drop",
            HunterTreeKit.steadyFlight(route, new HunterChooseRegearAirTarget(route)),
            new HunterAimAirApproach(leg.approach()),
            new ReactiveSelector("regear-safe-column-flight",
                new Guard(new Condition("safe-next-column", sensors -> safeNextColumn(route, site, sensors)), acceptSafeColumn()),
                new Guard(new Condition("regear-target-without-cut", leg::passedWithoutCut), new Sequence("note-then-abandon-passed-target", new HunterNoteMissedCut(route, leg), abandonPassedTarget())),
                new Guard(new Condition("fly-on-trail", leg::flying), flyAndWatch(route, leg, NO_DROP_ON_NEXT_CELL)))));
    }

    private static boolean safeNextColumn(HunterRoute route, HunterRegearDropSite site, Sensors sensors) {
        return site.cutReady(sensors)
            && Math.hypot(sensors.x() - route.regear().airTarget().getX() - 0.5, sensors.z() - route.regear().airTarget().getZ() - 0.5) <= HunterAirApproach.AIR_DISTANCE;
    }

    public static Node acceptSafeColumn() {
        return HunterTreeKit.fallback("SAFE_DROP", new Succeed(), new Fail(FailureCode.REFUSED, "safe drop column rejected"));
    }

    public static Node abandonPassedTarget() {
        return HunterTreeKit.fallback("SAFE_DROP_PASSED", new Fail(FailureCode.UNREACHABLE, PASSED_TARGET), new Fail(FailureCode.UNREACHABLE, PASSED_TARGET));
    }

    public static Node flyAndWatch(HunterRoute route, HunterAirLeg leg, String noDropMessage) {
        return HunterTreeKit.fallback("SAFE_DROP_FLIGHT", new Parallel("fly-and-watch-safe-drop", ParallelPolicy.ALL, RestartPolicy.ONCE,
            HunterTravelTree.airborne(route, leg.approach()), leg.watch()),
            new Fail(FailureCode.UNREACHABLE, noDropMessage));
    }
}
