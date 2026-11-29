package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConfirmShulkerPlacement;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConsumedChestTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRecoverShulkerTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearReturnTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import net.minecraft.util.math.BlockPos;

public final class HunterRegearCleanupTree {
    private HunterRegearCleanupTree() {}

    public static Node build(HunterRoute route) {
        HunterRegear regear = route.regear();
        HunterRegearChest chest = regear.spare().running() && regear.spare().pos() != null ? regear.spare() : regear.service();
        return new Sequence("cleanup-regear-before-end",
            attempt(route, "CLOSE", ContainerTree.close(route.outputs())),
            attempt(route, "RETURN_SITE", new Selector("return-to-cleanup-site",
                new Condition("already-near-regear-site", sensors -> !regear.awayFromSite()),
                new Deferred("cleanup-return-to-site", () -> HunterRegearReturnTree.build(route))).propagateFailures()),
            attempt(route, "WALK_SHULKER", new Selector("walk-to-cleanup-shulker",
                new Condition("no-shulker-walk-needed", sensors -> sensors.gliding() || !regear.supply().standing() || !farFrom(route, regear.supply().shulker().pos())),
                new Deferred("cleanup-walk-to-shulker", () -> GroundTravel.build(regear.supply().shulker().pos(), 2, route.baritone(), route.outputs()))).propagateFailures()),
            attempt(route, "SHULKER", new Deferred("cleanup-recover-shulker", () -> recoverShulker(route))),
            attempt(route, "WALK_CHEST", new Selector("walk-to-cleanup-chest",
                new Condition("no-chest-walk-needed", sensors -> sensors.gliding() || !chest.present(route.world()) || !farFrom(route, chest.pos())),
                new Deferred("cleanup-walk-to-chest", () -> GroundTravel.build(chest.pos(), 2, route.baritone(), route.outputs()))).propagateFailures()),
            attempt(route, "BREAK_SERVICE", new Selector("cleanup-break-service-chest",
                new Condition("service-chest-absent", sensors -> !chest.present(route.world())),
                cleanupBreakChest(route, chest)).propagateFailures()),
            attempt(route, "COLLECT_SERVICE", new Selector("cleanup-collect-service-obsidian",
                new Condition("no-broken-service-chest", sensors -> !chest.broken(route.world())),
                cleanupCollectObsidian(route, chest)).propagateFailures()),
            attempt(route, "SAVE", new HunterFinishRegearCleanup(route)));
    }

    public static Node inPlace(HunterRoute route) {
        HunterRegear regear = route.regear();
        HunterRegearChest chest = regear.spare().running() && regear.spare().pos() != null ? regear.spare() : regear.service();
        String[] blocked = new String[1];
        return new Selector("resume-regear-cleanup-in-place",
            new Condition("no-regear-to-store", sensors -> !regear.cleanupNeeded()),
            new Sequence("store-regear-in-place", new Condition("regear-reachable-on-site", sensors -> (blocked[0] = HunterResumeCleanupSite.blocked(route)) == null),
                inPlaceAttempt(route, "CLOSE", ContainerTree.close(route.outputs())),
                inPlaceAttempt(route, "SHULKER", new Deferred("resume-recover-shulker", () -> recoverShulker(route))),
                inPlaceAttempt(route, "BREAK_SERVICE", new Selector("resume-break-service-chest",
                    new Condition("service-chest-absent", sensors -> !chest.present(route.world())), cleanupBreakChest(route, chest)).propagateFailures()),
                inPlaceAttempt(route, "COLLECT_SERVICE", new Selector("resume-collect-service-obsidian",
                    new Condition("no-broken-service-chest", sensors -> !chest.broken(route.world())), cleanupCollectObsidian(route, chest)).propagateFailures()),
                inPlaceAttempt(route, "SAVE", new HunterFinishRegearCleanup(route))),
            new HunterNoteResumeCleanupSkipped(route, () -> blocked[0] == null ? "unknown" : blocked[0]));
    }

    private static Node inPlaceAttempt(HunterRoute route, String stage, Node child) {
        int ticks = Math.max(1, route.settings().integer("regear-seconds") * 20 / 6 - 1);
        return new Selector("best-effort-in-place(" + stage + ")", new RecordFailure(HunterRunState.failureKey(), new Timeout(ticks, child)),
            new Sequence("note-in-place-failure(" + stage + ")", new HunterNoteCleanupFailure(route, stage),
                new HunterNoteResumeCleanupSkipped(route, () -> "failed-" + stage.toLowerCase())), new Succeed());
    }

    private static Node recoverShulker(HunterRoute route) {
        if (!route.regear().supply().standing()) return new Succeed();
        return new Sequence("confirm-and-recover-shulker", new Timeout(240, new HunterConfirmShulkerPlacement(route)), HunterRecoverShulkerTree.build(route));
    }

    private static boolean farFrom(HunterRoute route, BlockPos pos) {
        return pos != null && pos.getSquaredDistance(route.world().feet()) > 16;
    }

    private static Node attempt(HunterRoute route, String stage, Node child) {
        int ticks = Math.max(1, route.settings().integer("regear-seconds") * 20 / 6 - 1);
        return new Selector("best-effort(" + stage + ")", new RecordFailure(HunterRunState.failureKey(), new Timeout(ticks, child)),
            new HunterNoteCleanupFailure(route, stage), new Succeed());
    }

    private static Deferred cleanupBreakChest(HunterRoute route, HunterRegearChest chest) {
        return new Deferred("cleanup-break-chest", () -> new Timeout(700, HunterConsumedChestTree.breakChest(route, chest)));
    }

    private static Deferred cleanupCollectObsidian(HunterRoute route, HunterRegearChest chest) {
        return new Deferred("cleanup-collect-obsidian", () -> new Timeout(600, HunterRegearTree.collectObsidian(route, chest)));
    }
}
