package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.farmer.MissionJournal;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.EquipmentTree;
import java.util.Set;
import net.minecraft.item.Items;

public final class HunterCheckIgnite extends Decorator {
    public HunterCheckIgnite(HunterCheckContext check) {
        super("hunter-check-ignite", new Sequence("hunter-equip-and-use-flint",
            EquipmentTree.prepareHeld(new InventoryLayout(check.route.world), stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse(),
                7, check.route.outputs, new MissionJournal(1)),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new HunterIgnite(check))));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) { return child().execute(ctx); }
}
