package com.hunterbuddy.behavior.trees.base;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.base.BaseVisitContext;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import java.util.ArrayList;
import java.util.List;
import com.hunterbuddy.behavior.mc.logistics.LogisticsInventory;
import net.minecraft.item.ItemStack;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.nodes.flow.TreeOperations;

public final class BaseDepartureInventoryTree {
    private BaseDepartureInventoryTree() {}

    public static Node build(BaseVisitContext visit) {
        return new Deferred("departure-slots-confirmed", () -> {
            InventoryLayout layout = new InventoryLayout(visit.logistics.world, LogisticsInventory.toolTag(visit.logistics.profile));
            List<Node> slots = new ArrayList<>();
            for (int slot = 0; slot < 5; slot++) {
                slots.add(EquipmentTree.prepareHeld(layout, layout.filter(slot), slot,
                    visit.logistics.outputs, visit.logistics.mission));
            }
            slots.add(TreeOperations.unless("no shelter block available",
                () -> layout.find(layout.filter(5), 0) < 0,
                EquipmentTree.prepareHeld(layout, layout.filter(5), 5, visit.logistics.outputs, visit.logistics.mission)));
            slots.add(EquipmentTree.prepareHeld(layout, ItemStack::isEmpty, 8, visit.logistics.outputs, visit.logistics.mission));
            return new Sequence("hotbar-ready-and-slot-free", slots.toArray(Node[]::new));
        });
    }
}
