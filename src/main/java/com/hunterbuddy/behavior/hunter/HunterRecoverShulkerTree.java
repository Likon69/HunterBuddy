package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.PickupItem;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.trees.EquipmentTree;

public final class HunterRecoverShulkerTree {
    private HunterRecoverShulkerTree() {}

    static Node build(HunterRoute route) {
        var shulker = route.regear.shulker;
        return new Timeout(900, new Selector("recover-supply-shulker",
            new Sequence("collect-broken-supply-shulker", new Condition("shulker-already-broken", sensors -> shulker.broken()),
                new PickupItem(shulker.pos(), shulker.filter(), shulker::beforePickup, "shulker", route.world, route.baritone, route.outputs, route.journal),
                new HunterNoteShulkerRecovered(route)),
            EquipmentTree.recover(shulker, route.world, route.baritone, route.outputs, route.journal)).propagateFailures());
    }
}
