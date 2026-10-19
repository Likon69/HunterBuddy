package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import java.util.function.BooleanSupplier;

public final class HunterSkipCrossingTree {
    private HunterSkipCrossingTree() {}

    public static Node build(HunterCheckContext check) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        return new Timeout(10 * step, new RepeatUntil("crossing-finished", check::finished, 64, new ReactiveSelector("skip-crossing",
            guard("crossing-failed", check::failed, HunterPortalCheckTree.fallback("ABORT",
                new Sequence("abort-crossing", new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                    new Timeout(step, new HunterMarkSkip(check, HunterNode.Skip.FAILED)), new HunterBeginStage(check, "PERSIST"),
                    new Timeout(step, new HunterPersistCheck(check))), new HunterMarkPersistFailed(check))),
            guard("crossed", check::inDestination, HunterPortalCheckTree.fallback("CROSSED",
                new Sequence("crossed", new HunterBeginStage(check, "CROSSED"), new Timeout(step, new HunterClassifyArrival(check)),
                    new Timeout(step, new HunterMarkSkip(check, HunterNode.Skip.EXPLORED)), new HunterPushCrossing(check), new HunterSwitchRouteDimension(check),
                    new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))), new HunterMarkPersistFailed(check))),
            guard("source-portal-lit", check::sourcePortalLit, HunterPortalCheckTree.fallback("ENTER",
                new Sequence("enter-crossing", new HunterBeginStage(check, "ENTER"), new Timeout(step, HunterPortalCheckTree.enter(check))),
                new HunterMarkCheckFailed(check, "ENTER", HunterCheckRecord.Result.ABORTED))),
            guard("frame-complete", check::frameComplete, HunterPortalCheckTree.fallback("IGNITE",
                new Sequence("ignite-crossing", new HunterBeginStage(check, "IGNITE"), new Timeout(step, HunterPortalCheckTree.ignite(check))),
                new HunterMarkCheckFailed(check, "IGNITE", HunterCheckRecord.Result.FAILED_PLACEMENT))),
            guard("frame-site-reached", check::frameSiteReached, HunterPortalCheckTree.fallback("BUILD",
                new Sequence("build-crossing", new HunterBeginStage(check, "BUILD"),
                    new Deferred("place-frame-in-air", () -> new Timeout(step, HunterPortalCheckTree.frame(check)))),
                new HunterMarkCheckFailed(check, "BUILD", HunterCheckRecord.Result.FAILED_PLACEMENT))),
            guard("at-crossing-point", check::atCheckArea, HunterPortalCheckTree.fallback("SITE_CHECK",
                new Sequence("crossing-site", new HunterBeginStage(check, "SITE_CHECK"), HunterPortalCheckTree.siteSelection(check, step)),
                new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.ABORTED))),
            guard("crossing-point-not-reached", () -> true, HunterPortalCheckTree.fallback("NAVIGATE",
                new Sequence("navigate-crossing", new HunterBeginStage(check, "NAVIGATE"), new Timeout(step, new Sequence("reach-crossing-point",
                    HunterTravelTree.build(check.route, () -> check.source.block()), new HunterNoteCheckArea(check)))),
                new HunterMarkCheckFailed(check, "NAVIGATE", HunterCheckRecord.Result.ABORTED))))));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
