package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAimAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterWatchAirFlight;
import com.hunterbuddy.behavior.hunter.route.composition.HunterNoteReturnFailure;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterTreeKit;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;

public final class HunterRegearReturnTree {
    private static final String NO_DROP_ON_SITE = "no safe air drop on the regear site";

    private HunterRegearReturnTree() {}

    public static Node build(HunterRoute route) {
        HunterRegearReturnSite site = new HunterRegearReturnSite(route);
        return new Timeout(HunterTreeKit.regearTicks(route),
            new RepeatUntil("regear-site-landed", route.regear()::landedOnSite, route.settings().integer("regear-return-attempts"),
                HunterTreeKit.fallback("RETURN_AIR", flyBackAndDrop(route, site), retryAfterRecovery(route))));
    }

    private static Node flyBackAndDrop(HunterRoute route, HunterRegearReturnSite site) {
        return new Sequence("fly-back-and-drop-on-the-regear-site", glidingOrTakeoff(route),
            flyTowardSite(route, site), HunterAirAnchorTree.build(route, route.regear().drop(), site));
    }

    private static Node glidingOrTakeoff(HunterRoute route) {
        return new Selector("gliding-or-take-off", new Condition("gliding", Sensors::gliding), HunterAirDropTree.takeoff(route));
    }

    private static Node flyTowardSite(HunterRoute route, HunterRegearReturnSite site) {
        HunterAirLeg leg = new HunterAirLeg(HunterAirApproach.regear(route, route.regear()::site), new HunterWatchAirFlight(route), site::cutReady);
        return new Timeout(HunterTreeKit.regearTicks(route), new Sequence("fly-toward-the-regear-site", new HunterAimAirApproach(leg.approach()),
            new ReactiveSelector("regear-site-flight",
                new Guard(new Condition("cut-ready-over-the-box", site::cutReady), HunterRegearAirTree.acceptSafeColumn()),
                new Guard(new Condition("site-passed-without-cut", leg::passedWithoutCut), HunterRegearAirTree.abandonPassedTarget()),
                new Guard(new Condition("fly-toward-site", leg::flying), HunterRegearAirTree.flyAndWatch(route, leg, NO_DROP_ON_SITE)))));
    }

    private static Node retryAfterRecovery(HunterRoute route) {
        return new Sequence("recover-before-return-retry", HunterRegearAirTree.recoverDrop(route),
            new HunterNoteReturnFailure(route), new Condition("return-attempts-left", sensors -> route.regear().returnAttemptsLeft()));
    }
}
