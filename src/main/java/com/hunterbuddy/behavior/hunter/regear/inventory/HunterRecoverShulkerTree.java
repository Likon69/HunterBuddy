package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;

public final class HunterRecoverShulkerTree {
    private HunterRecoverShulkerTree() {}

    public static Node build(HunterRoute route) {
        var shulker = route.regear().supply().shulker();
        return new Timeout(900, new Selector("recover-supply-shulker",
            new Sequence("collect-broken-supply-shulker", new Condition("shulker-already-broken", sensors -> shulker.broken()),
                EquipmentTree.pickup(shulker, route.world(), route.baritone(), route.outputs(), route.journal()),
                new HunterNoteShulkerRecovered(route)),
            EquipmentTree.recover(shulker, route.world(), route.baritone(), route.outputs(), route.journal())).propagateFailures());
    }
}
