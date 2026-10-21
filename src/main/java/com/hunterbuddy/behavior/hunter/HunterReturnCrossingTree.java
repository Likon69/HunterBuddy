package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.RepeatUntil;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import java.util.function.BooleanSupplier;

public final class HunterReturnCrossingTree {
    private HunterReturnCrossingTree() {}

    public static Node build(HunterCheckContext check) {
        int step = check.route.settings.integer("portal-stage-seconds") * 20;
        int cleanup = check.route.settings.integer("portal-cleanup-seconds") * 20;
        return new Timeout(10 * step + cleanup, new RepeatUntil("return-crossing-finished", check::finished, 64,
            new ReactiveSelector("return-crossing",
                guard("return-failed", check::failed, HunterPortalCheckTree.fallback("ABORT",
                    new Sequence("abort-return", new HunterBeginStage(check, "ABORT"), new HunterAbortCheck(check),
                        new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))), new HunterMarkPersistFailed(check))),
                guard("return-ready-to-persist", check::readyToPersist, HunterPortalCheckTree.fallback("PERSIST",
                    new Sequence("persist-return", new HunterBeginStage(check, "PERSIST"), new Timeout(step, new HunterPersistCheck(check))),
                    new HunterMarkPersistFailed(check))),
                guard("return-frame-to-recover", check::ownFrameToRecover, HunterPortalCheckTree.fallback("CLEANUP",
                    new Sequence("recover-original-frame", new HunterBeginStage(check, "CLEANUP"), new Timeout(cleanup,
                        new Sequence("prepare-and-clean-original-frame",
                            new Deferred("original-frame-area", () -> check.returnCrossing.placed().stream()
                                .allMatch(point -> check.route.world.loaded(point.block())) ? new Succeed()
                                : HunterTravelTree.build(check.route, () -> check.returnCrossing.source().block())),
                            new HunterPrepareReturnCleanup(check),
                            new Deferred("original-frame-cleanup", () -> check.placed.isEmpty() ? new HunterForgetSourcePortal(check) : HunterPortalCheckTree.cleanup(check))))),
                    new HunterMarkCheckFailed(check, "CLEANUP", HunterCheckRecord.Result.ABORTED))),
                guard("return-crossed", check::inDestination, HunterPortalCheckTree.fallback("CROSSED",
                    new Sequence("complete-return", new HunterBeginStage(check, "CROSSED"), new Timeout(step, new HunterCompleteReturn(check))),
                    new HunterMarkCheckFailed(check, "CROSSED", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-portal-lit", check::sourcePortalLit, HunterPortalCheckTree.fallback("ENTER",
                    new Sequence("enter-return-portal", new HunterBeginStage(check, "ENTER"), new Timeout(step, HunterPortalCheckTree.enter(check))),
                    new HunterMarkCheckFailed(check, "ENTER", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-frame-complete", check::frameComplete, HunterPortalCheckTree.fallback("IGNITE",
                    new Sequence("ignite-return-portal", new HunterBeginStage(check, "IGNITE"), new Timeout(step, HunterPortalCheckTree.ignite(check))),
                    new HunterMarkCheckFailed(check, "IGNITE", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-frame-site-reached", check::frameSiteReached, HunterPortalCheckTree.fallback("BUILD",
                    new Sequence("build-return-portal", new HunterBeginStage(check, "BUILD"),
                        new Deferred("return-frame-in-air", () -> new Timeout(step, HunterPortalCheckTree.frame(check)))),
                    new HunterMarkCheckFailed(check, "BUILD", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-portal-not-searched", () -> check.atCheckArea() && !check.returnPortalSearched, HunterPortalCheckTree.fallback("FIND",
                    new Sequence("find-return-portal", new HunterBeginStage(check, "FIND"), new Timeout(step, new HunterFindReturnPortal(check))),
                    new HunterMarkCheckFailed(check, "FIND", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("at-return-point", check::atCheckArea, HunterPortalCheckTree.fallback("SITE_CHECK",
                    new Sequence("return-site", new HunterBeginStage(check, "SITE_CHECK"), HunterPortalCheckTree.siteSelection(check, step)),
                    new HunterMarkCheckFailed(check, "SITE_CHECK", HunterCheckRecord.Result.FAILED_RETURN))),
                guard("return-point-not-reached", () -> true, HunterPortalCheckTree.fallback("NAVIGATE",
                    new Sequence("navigate-return", new HunterBeginStage(check, "NAVIGATE"), new Timeout(step,
                        new Sequence("reach-return-point", HunterTravelTree.build(check.route, () -> check.source.block()), new HunterNoteCheckArea(check)))),
                    new HunterMarkCheckFailed(check, "NAVIGATE", HunterCheckRecord.Result.FAILED_RETURN))))));
    }

    private static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }
}
