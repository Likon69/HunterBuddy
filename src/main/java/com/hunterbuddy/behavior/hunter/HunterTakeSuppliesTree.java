package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.mc.InventoryBridge;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.TransferItems;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.item.Items;

public final class HunterTakeSuppliesTree {
    private HunterTakeSuppliesTree() {}

    static Node build(HunterRoute route) {
        InventoryBridge inventory = route.outputs.inventory();
        List<HunterSupplyTake> takes = HunterRegearNeeds.plan(route.regear.needs.all(true), inventory.containerContents(),
            route.regear.needs.freeSlots(), route.world.count(Items.OBSIDIAN), route.regear.roundKind);
        List<Node> steps = new ArrayList<>();
        int budget = 100;
        for (HunterSupplyTake take : takes) {
            int ticks = take.partial() ? 1_200 : 240;
            budget += ticks;
            steps.add(new Timeout(ticks, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
                new TransferItems(inventory, () -> take.transaction(inventory), null, route.journal,
                    "supply " + take.kind().label + " x" + take.count(), null, ctx -> route.regear.noteShulkerContents(ctx)))));
        }
        steps.add(new HunterConfirmSupplies(route));
        route.runtime.log("REGEAR_TAKE_PLAN " + takes.stream().map(take -> take.kind().label + "x" + take.count() + "@" + take.slot()).toList());
        return new Timeout(budget, new Sequence("take-supplies", steps.toArray(Node[]::new)));
    }
}
