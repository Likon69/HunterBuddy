package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.InventoryBridge;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.TransferItems;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.ContainerTree;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.item.Items;

public final class HunterTakeSuppliesTree {
    private HunterTakeSuppliesTree() {}

    public static Node build(HunterRoute route) {
        InventoryBridge inventory = route.outputs().inventory();
        List<HunterSupplyTake> takes = HunterRegearNeeds.plan(route.regear().needs().all(true), inventory.containerContents(),
            route.regear().needs().freeSlots(), route.world().count(Items.OBSIDIAN), route.regear().roundsState().roundKind());
        List<Node> steps = new ArrayList<>();
        int budget = 100;
        for (HunterSupplyTake take : takes) {
            int ticks = take.partial() ? 1_200 : 240;
            budget += ticks;
            steps.add(takeSupply(route, inventory, take, ticks));
        }
        int worn = route.world().countMatching(HunterSupplyKind::wornElytra);
        if (worn > 0 && route.regear().roundsState().roundKind() == HunterSupplyKind.ELYTRAS) {
            budget += 1_200;
            steps.add(depositWornElytras(route));
            steps.add(new InventoryMilestone("record-shulker-contents-after-deposit", route.regear()::noteShulkerContents));
            route.runtime().log("REGEAR_ELYTRA_SWAP worn=" + worn + " taken=" + takes.stream().filter(take -> take.kind() == HunterSupplyKind.ELYTRAS).mapToInt(HunterSupplyTake::count).sum());
        }
        steps.add(new HunterConfirmSupplies(route));
        route.runtime().log("REGEAR_TAKE_PLAN " + takes.stream().map(take -> take.kind().label + "x" + take.count() + "@" + take.slot()).toList());
        return new Timeout(budget, new Sequence("take-supplies", steps.toArray(Node[]::new)));
    }

    private static Node takeSupply(HunterRoute route, InventoryBridge inventory, HunterSupplyTake take, int ticks) {
        return new Timeout(ticks, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
                new TransferItems(inventory, () -> take.transaction(inventory), null, route.journal(),
                    "supply " + take.kind().label + " x" + take.count(), null, ctx -> route.regear().noteShulkerContents(ctx))));
    }

    private static Node depositWornElytras(HunterRoute route) {
        return new Selector("deposit-worn-elytras-or-keep-them", ContainerTree.deposit(route.outputs(), HunterSupplyKind::wornElytra, route.journal(), "return worn elytras"),
                new Condition("keep-worn-elytras", sensors -> true));
    }
}
