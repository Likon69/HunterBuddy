package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegearTree;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.world.PickupItem;
import com.hunterbuddy.behavior.nodes.world.PlaceBlock;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import java.util.Set;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterConsumedChestTree {
    private HunterConsumedChestTree() {}

    public static Node place(HunterRoute route, HunterRegearChest chest) {
        Key<BlockPos> key = new Key<>("hunter-regear-" + chest.name() + "-chest", BlockPos.class, Scope.OWNER, false);
        Node placement = new Timeout(100, new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT,
            new PlaceBlock(key, stack -> stack.isOf(Items.ENDER_CHEST), true, route.world(), route.outputs())));
        if (chest == route.regear().spare()) placement = HunterRegearTree.placementAttempt(route, "spare-chest", placement);
        return new Sequence("place-" + chest.name() + "-chest",
            new SetValue<>(key, ctx -> chest.pos()),
            EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), stack -> stack.isOf(Items.ENDER_CHEST), 4, route.outputs(), route.journal()),
            new HunterRequireSpareChest(route, chest),
            placement,
            new HunterNoteChestPlaced(route, chest));
    }

    public static Node breakChest(HunterRoute route, HunterRegearChest chest) {
        Key<BlockPos> key = new Key<>("hunter-regear-" + chest.name() + "-chest-break", BlockPos.class, Scope.OWNER, false);
        return new Sequence("break-" + chest.name() + "-chest",
            EquipmentTree.prepareHeldKeepingHotbar(new InventoryLayout(route.world()), HunterRegear::breakPickaxe, 5, route.outputs(), route.journal()),
            new SetValue<>(key, ctx -> chest.pos()),
            new Timeout(300, new WithLease(Set.of(Resource.MINING, Resource.SLOT, Resource.LOOK), LeasePolicy.WAIT,
                new Sequence("mine-" + chest.name() + "-chest", new HunterHoldBreakTool(route, chest),
                    new BreakBlock(key, false, route.world(), route.outputs()), new HunterReleaseBreakTool(route, chest)))));
    }

    public static Node pickUp(HunterRoute route, HunterRegearChest chest) {
        return new Selector("collect-" + chest.name() + "-obsidian", new Condition("obsidian-confirmed", sensors -> chest.confirmed()),
            new Deferred("pick-up-obsidian", () -> pickUpObsidian(route, chest))).propagateFailures();
    }

    static Node pickUpObsidian(HunterRoute route, HunterRegearChest chest) {
        return new Timeout(500, new Sequence("pick-up-obsidian",
            new PickupItem(chest.pos(), stack -> stack.isOf(Items.OBSIDIAN), () -> chest.baseline(), "obsidian",
                route.world(), route.baritone(), route.outputs(), route.journal()),
            new HunterConfirmObsidian(route, chest)));
    }
}
