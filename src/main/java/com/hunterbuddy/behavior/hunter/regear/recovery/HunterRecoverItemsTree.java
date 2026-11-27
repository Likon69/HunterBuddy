package com.hunterbuddy.behavior.hunter.regear.recovery;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConfirmShulkerPlacement;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterConsumedChestTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterLeaveStandingShulker;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRecoverShulkerTree;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;

public final class HunterRecoverItemsTree {
    private static final int ATTEMPTS = 3;

    private HunterRecoverItemsTree() {}

    public static Node build(HunterRoute route) {
        int ticks = route.settings().integer("regear-seconds") * 20;
        return new Timeout(ticks, new Sequence("recover-items-before-exit",
            recoverItemsBestEffort(ticks, route),
            new HunterForgetItems(route)));
    }

    private static Node recoverShulker(HunterRoute route) {
        return new Sequence("confirm-and-recover-shulker", new Timeout(240, new HunterConfirmShulkerPlacement(route)),
            HunterRecoverShulkerTree.build(route));
    }

    private static boolean storable(HunterRoute route) {
        HunterRegear regear = route.regear();
        return regear.supply().shulker() != null && regear.supply().shulker().pickedUpConfirmed() && !regear.supply().stored() && regear.supply().inInventory()
            && regear.service().placed() && regear.service().present(route.world());
    }

    private static Node chest(HunterRoute route, HunterRegearChest chest) {
        return new Selector("recover-" + chest.name() + "-chest-if-placed",
            new Condition(chest.name() + "-chest-not-placed", sensors -> !chest.placed() || chest.pos() == null),
            new Sequence("recover-" + chest.name() + "-chest",
                attempt(route, "BREAK_" + chest.name(), new Selector("break-" + chest.name() + "-chest-if-present",
                    new Condition(chest.name() + "-chest-absent", sensors -> !chest.present(route.world())),
                    new Retry(ATTEMPTS, 0, HunterConsumedChestTree.breakChest(route, chest))).propagateFailures()),
                attempt(route, "COLLECT_" + chest.name(), new Selector("collect-" + chest.name() + "-obsidian-if-broken",
                    new Condition(chest.name() + "-chest-not-broken", sensors -> !chest.broken(route.world())),
                    new Retry(ATTEMPTS, 0, HunterConsumedChestTree.pickUp(route, chest))).propagateFailures())));
    }

    private static Node attempt(HunterRoute route, String stage, Node child) {
        int ticks = Math.max(1, route.settings().integer("regear-seconds") * 20 / 3 - 1);
        return new Selector("best-effort(" + stage + ")", new RecordFailure(HunterRunState.failureKey(), new Timeout(ticks, child)),
            new HunterNoteCleanupFailure(route, stage), new Succeed());
    }

    private static Selector recoverStandingShulker(HunterRoute route) {
        return new Selector("recover-standing-shulker",
                    new Condition("no-shulker-standing", sensors -> !route.regear().supply().standing()),
                    new Retry(ATTEMPTS, 0, new Deferred("recover-shulker-once", () -> recoverShulker(route))));
    }

    private static Selector storeRecoveredShulker(HunterRoute route) {
        return new Selector("store-recovered-shulker",
                    new Condition("no-shulker-to-store", sensors -> !storable(route)),
                    new Retry(ATTEMPTS, 0, new Sequence("open-service-chest-and-store", HunterRegearTree.openServiceChest(route),
                        HunterRegearTree.openDelay(route), HunterRegearTree.storeShulker(route))));
    }

    private static Selector recoverItemsBestEffort(int ticks, HunterRoute route) {
        return new Selector("recover-items-best-effort", new Timeout(ticks - 1, new Sequence("recover-items",
                attempt(route, "CLOSE", ContainerTree.close(route.outputs())),
                attempt(route, "SHULKER", recoverStandingShulker(route).propagateFailures()),
                new HunterLeaveStandingShulker(route),
                attempt(route, "STORE", storeRecoveredShulker(route).propagateFailures()),
                chest(route, route.regear().service()),
                chest(route, route.regear().spare()))), new Succeed());
    }
}
