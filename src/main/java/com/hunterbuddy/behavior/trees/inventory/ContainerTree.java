package com.hunterbuddy.behavior.trees.inventory;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.nodes.inventory.CloseScreen;
import com.hunterbuddy.behavior.nodes.flow.If;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.navigation.LookAt;
import com.hunterbuddy.behavior.nodes.inventory.OpenContainer;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.inventory.TransferItems;
import com.hunterbuddy.behavior.nodes.inventory.WaitScreen;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

public final class ContainerTree {
    private ContainerTree() {}

    public static Node open(TemporaryEquipment equipment, WorldReader world, Outputs outputs, EquipmentJournal journal) {
        return new Sequence("open-tracked-equipment", open(equipment.pos(), world, outputs, journal),
            new InventoryMilestone("verify-opened-equipment", ctx -> {
                if (!equipment.tracked()) throw new IllegalStateException("temporary equipment position is not tracked");
                if (!equipment.enderChest() && !equipment.signature().matchesContents(outputs.inventory().containerContents()))
                    throw new IllegalStateException("placed shulker content differs from expected signature");
                equipment.milestone(ctx, "opened");
            }));
    }

    public static Node open(BlockPos pos, WorldReader world, Outputs outputs, EquipmentJournal journal) {
        Key<TargetPoint> target = new Key<>("container-look-" + pos.toShortString(), TargetPoint.class, Scope.OWNER, false);
        return new Timeout(160, new WithLease(Set.of(Resource.LOOK, Resource.SCREEN, Resource.INTERACT), LeasePolicy.WAIT,
            new Sequence("open-container", new SetValue<>(target, ctx -> new TargetPoint(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)),
                new LookAt(target, 90, world, outputs), new OpenContainer(pos, outputs.inventory()), new WaitScreen(outputs.inventory()),
                new InventoryMilestone("container-opened", ctx -> {
                    if (!outputs.inventory().at(pos)) throw new IllegalStateException("different container claimed");
                    journal.milestone(ctx, "opened at=" + pos.toShortString());
                }))));
    }

    public static Node close(Outputs outputs) {
        return new Timeout(100, new WithLease(Set.of(Resource.SCREEN), LeasePolicy.WAIT, new CloseScreen(outputs.inventory())));
    }

    public static Node transfer(Outputs outputs, Supplier<InventoryTransaction> transaction, EquipmentJournal journal, String label) {
        return new Timeout(120, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(outputs.inventory(), transaction, null, journal, label)));
    }

    public static Node deposit(Outputs outputs, Predicate<ItemStack> filter, EquipmentJournal journal, String label) {
        return new Timeout(1_200, new WithLease(Set.of(Resource.INVENTORY), LeasePolicy.WAIT,
            new TransferItems(outputs.inventory(), () -> outputs.inventory().firstDeposit(filter), filter, journal, label)));
    }
}
