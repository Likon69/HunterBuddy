package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.TemporaryEquipment;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Succeed;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.ContainerTree;

public final class HunterRegearCleanupTree {
    private HunterRegearCleanupTree() {}

    static Node build(HunterRoute route) {
        HunterRegear regear = route.regear;
        HunterRegearChest chest = regear.spare.running && regear.spare.pos != null ? regear.spare : regear.service;
        return new Sequence("cleanup-regear-before-end",
            attempt(route, "CLOSE", ContainerTree.close(route.outputs)),
            attempt(route, "RETURN_SITE", new Selector("return-to-cleanup-site",
                new Condition("already-near-regear-site", sensors -> !regear.awayFromSite()),
                new Deferred("cleanup-return-to-site", () -> HunterTravelTree.build(route, regear::site))).propagateFailures()),
            attempt(route, "SHULKER", new Deferred("cleanup-recover-shulker", () -> recoverShulker(route))),
            attempt(route, "BREAK_SERVICE", new Selector("cleanup-break-service-chest",
                new Condition("service-chest-absent", sensors -> !chest.present(route.world)),
                new Deferred("cleanup-break-chest", () -> new Timeout(700, HunterConsumedChestTree.breakChest(route, chest)))).propagateFailures()),
            attempt(route, "COLLECT_SERVICE", new Selector("cleanup-collect-service-obsidian",
                new Condition("no-broken-service-chest", sensors -> !chest.broken(route.world)),
                new Deferred("cleanup-collect-obsidian", () -> new Timeout(600, HunterRegearTree.collectObsidian(route, chest)))).propagateFailures()),
            attempt(route, "SAVE", new HunterFinishRegearCleanup(route)));
    }

    private static Node recoverShulker(HunterRoute route) {
        TemporaryEquipment equipment = route.regear.shulker;
        if (equipment == null || !equipment.tracked()) return new Succeed();
        return HunterRecoverShulkerTree.build(route);
    }

    private static Node attempt(HunterRoute route, String stage, Node child) {
        int ticks = Math.max(1, route.settings.integer("regear-seconds") * 20 / 6 - 1);
        return new Selector("best-effort(" + stage + ")", new RecordFailure(HunterRoute.FAILURE, new Timeout(ticks, child)),
            new HunterNoteCleanupFailure(route, stage), new Succeed());
    }
}
