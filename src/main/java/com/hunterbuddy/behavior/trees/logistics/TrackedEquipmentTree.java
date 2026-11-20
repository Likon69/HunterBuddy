package com.hunterbuddy.behavior.trees.logistics;

import com.hunterbuddy.behavior.nodes.flow.TreeOperations;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import com.hunterbuddy.behavior.nodes.world.BreakEquipment;
import com.hunterbuddy.behavior.nodes.logistics.ConfirmEquipmentPlacement;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.world.PickupItem;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;

public final class TrackedEquipmentTree {
    private TrackedEquipmentTree() {}

    public static Node place(LogisticsContext logistics, String role) {
        return new Selector("placed-" + role,
            TreeOperations.guard("tracked block present " + role, () -> logistics.placed(role)),
            new ConfirmEquipmentPlacement(logistics, role),
            new Deferred("place-" + role, () -> new Sequence("prepare-and-place-" + role,
                role.equals(LogisticsRoles.CHEST) ? LogisticsOperations.prepare(logistics, InventoryLayout::silkPickaxe, 1) : new Succeed(),
                LogisticsOperations.prepare(logistics, logistics.equipment(role).filter(), role.equals(LogisticsRoles.CHEST) ? 4 : 8),
                EquipmentTree.place(logistics.equipment(role), logistics.world, logistics.outputs)))).propagateFailures();
    }

    public static Node recover(LogisticsContext logistics, String role) {
        return TreeOperations.unless("recovered-" + role, () -> logistics.returned(role),
            new Deferred("break-and-pick-up-" + role, () -> recovery(logistics, role)));
    }

    private static Node recovery(LogisticsContext logistics, String role) {
        TemporaryEquipment item = logistics.equipment(role);
        Key<BlockPos> key = new Key<>("logistics-recover-" + role, BlockPos.class, Scope.OWNER, false);
        Node breaking = TreeOperations.unless("break already observed " + role,
            () -> (item.broken() || item.breakRequested()) && logistics.world.cleared(item.pos()),
            new WithLease(Set.of(Resource.MINING), LeasePolicy.WAIT,
                new BreakEquipment(item, key, logistics.world, logistics.outputs)));
        Node tool = item.enderChest()
            ? LogisticsOperations.prepare(logistics, InventoryLayout::silkPickaxe, 1)
            : new Succeed();
        return new Timeout(800, new Sequence("recover-equipment-" + role,
            ContainerTree.close(logistics.outputs), tool, new SetValue<>(key, ctx -> item.pos()), breaking,
            new InventoryMilestone("break-confirmed-" + role, ctx -> {
                if (!item.breakRequested()) throw new IllegalStateException("missing break intent for " + role);
                item.broken(ctx);
            }),
            new PickupItem(item.pos(), item.filter(), item::beforePickup, role,
                logistics.world, logistics.baritone, logistics.outputs, logistics.mission),
            new InventoryMilestone("pickup-verified-" + role, ctx -> {
                item.pickedUp(ctx);
                logistics.outputs.mining().forgetTemporaryBlock(item.pos());
                if (item.enderChest()) logistics.outputs.mining().forgetTemporaryChest(item.pos());
                logistics.save(ctx, "picked up " + role + " at=" + item.pos().toShortString());
            })));
    }
}
