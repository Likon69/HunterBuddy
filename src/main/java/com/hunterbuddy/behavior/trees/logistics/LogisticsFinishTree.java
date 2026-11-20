package com.hunterbuddy.behavior.trees.logistics;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;
import com.hunterbuddy.behavior.trees.inventory.ContainerTree;

public final class LogisticsFinishTree {
    private LogisticsFinishTree() {}

    public static Node build(LogisticsContext logistics) {
        return new Sequence("recover-ender-chest-and-exit",
            ContainerTree.close(logistics.outputs), TrackedEquipmentTree.recover(logistics, LogisticsRoles.CHEST),
            new Deferred("restore-available-hotbar", () -> {
                List<Node> nodes = new ArrayList<>();
                for (int slot = 0; slot < logistics.layout.size(); slot++) {
                    Predicate<ItemStack> filter = logistics.layout.filter(slot);
                    if (logistics.layout.find(filter, 0) >= 0) nodes.add(LogisticsOperations.prepare(logistics, filter, slot));
                }
                nodes.add(LogisticsOperations.prepare(logistics, ItemStack::isEmpty, 8));
                return new Sequence("fixed-hotbar-and-free-slot", nodes.toArray(Node[]::new));
            }), ProtectionExitTree.build(logistics));
    }
}
