package com.hunterbuddy.behavior.mc.inventory;

import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.capacity;
import static com.hunterbuddy.behavior.mc.inventory.InventoryStacks.item;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

final class InventoryPlanner {
    private final WorldReader world;
    private final InventoryScreenSession session;

    InventoryPlanner(WorldReader world, InventoryScreenSession session) {
        this.world = world;
        this.session = session;
    }

    InventoryTransaction firstTransfer() {
        if (!session.ready() || !session.container()) {
            throw new IllegalStateException("owned chest is not synchronized");
        }
        for (Slot from : session.handler().slots) {
            if (from.inventory == world.client().player.getInventory() || from.getStack().isEmpty() || !from.canTakeItems(world.client().player)) continue;
            for (Slot to : session.handler().slots) {
                if (to.inventory != world.client().player.getInventory() || to.getIndex() < 0 || to.getIndex() > 8 || !to.getStack().isEmpty()) continue;
                return new InventoryTransaction(session.handler().syncId, from.id, to.id, item(from.getStack()), from.getStack().getCount(), SlotActionType.SWAP);
            }
        }
        throw new IllegalStateException("chest needs an item and an empty player hotbar slot");
    }

    boolean hasMatchingItem(Predicate<ItemStack> filter) {
        if (!session.ready()) return false;
        for (Slot slot : session.handler().slots) {
            if (slot.inventory == world.client().player.getInventory() && !slot.getStack().isEmpty() && filter.test(slot.getStack())) return true;
        }
        return false;
    }

    InventoryTransaction firstDeposit(Predicate<ItemStack> filter) {
        return firstDeposit(filter, FailureCode.NO_OPTION);
    }

    InventoryTransaction firstDeposit(Predicate<ItemStack> filter, FailureCode fullCode) {
        if (!session.ready() || !session.container()) {
            throw new IllegalStateException("owned chest is not synchronized");
        }
        for (Slot from : session.handler().slots) {
            if (from.inventory != world.client().player.getInventory() || from.getStack().isEmpty()
                || !filter.test(from.getStack()) || !from.canTakeItems(world.client().player)) continue;
            if (!depositAllowed(from)) throw new IllegalStateException("deposit would enter the reserve of 25 obsidian");
            for (Slot to : session.handler().slots) {
                if (to.inventory == world.client().player.getInventory() || !to.canInsert(from.getStack()) || capacity(to, from.getStack()) == 0) continue;
                return new InventoryTransaction(session.handler().syncId, from.id, to.id, item(from.getStack()), from.getStack().getCount(), SlotActionType.QUICK_MOVE);
            }
        }
        throw new OperationFailure(fullCode, "chest has no free space for a deposit");
    }

    boolean depositAllowed(Slot from) {
        if (from.inventory != world.client().player.getInventory() || !from.getStack().isOf(net.minecraft.item.Items.OBSIDIAN)) return true;
        int capacity = 0;
        for (Slot to : session.handler().slots) if (to.inventory != from.inventory && to.canInsert(from.getStack())) capacity += capacity(to, from.getStack());
        return Math.min(from.getStack().getCount(), capacity) <= Math.max(0, world.count(net.minecraft.item.Items.OBSIDIAN) - 25);
    }

    List<ItemStack> containerContents() {
        if (!session.container()) throw new IllegalStateException("owned container required");
        return session.handler().slots.stream().filter(slot -> slot.inventory != world.client().player.getInventory()).map(slot -> slot.getStack().copy()).toList();
    }

    InventoryTransaction playerSwap(int fromIndex, int hotbar) {
        if (!session.ready() || session.handler() != world.client().player.playerScreenHandler) throw new IllegalStateException("owned player inventory required");
        Slot from = session.playerSlot(fromIndex);
        Slot to = session.playerSlot(hotbar);
        return new InventoryTransaction(0, from.id, to.id, item(from.getStack()), from.getStack().getCount(), SlotActionType.SWAP);
    }

    InventoryTransaction takeStack(int containerSlot, ItemStack expected) {
        if (!session.container() || containerSlot < 0 || containerSlot >= containerContents().size()) throw new IllegalStateException("container slot missing");
        Slot from = session.handler().slots.get(containerSlot);
        if (!ItemStack.areEqual(from.getStack(), expected)) throw new IllegalStateException("precise stack changed");
        Slot free = session.handler().slots.stream().filter(slot -> slot.inventory == world.client().player.getInventory()
            && slot.getIndex() < 36 && slot.getStack().isEmpty()).findFirst().orElseThrow(() -> new IllegalStateException("free player slot required"));
        return new InventoryTransaction(session.handler().syncId, from.id, free.id, item(expected), expected.getCount(), SlotActionType.QUICK_MOVE);
    }

    boolean mergesWithoutNewSlot(ItemStack expected, int maximum) {
        if (!session.container()) return false;
        int count = Math.min(expected.getCount(), maximum);
        if (count < 1) return false;
        int total = 0;
        for (Slot slot : session.handler().slots) {
            if (slot.inventory != world.client().player.getInventory() || slot.getIndex() >= 36
                || slot.getStack().isEmpty() || !slot.canInsert(expected)) continue;
            int available = capacity(slot, expected);
            if (count < expected.getCount() && available >= count) return true;
            total += available;
        }
        return count == expected.getCount() && total >= count;
    }

    InventoryTransaction takeStackUpTo(int containerSlot, ItemStack expected, int maximum) {
        if (maximum < 1) throw new IllegalArgumentException("positive stock transfer required");
        if (expected.getCount() <= maximum) return takeStack(containerSlot, expected);
        if (!session.container() || containerSlot < 0 || containerSlot >= containerContents().size()) {
            throw new IllegalStateException("stock container slot missing");
        }
        Slot from = session.handler().slots.get(containerSlot);
        if (!ItemStack.areEqual(from.getStack(), expected)) throw new IllegalStateException("stock source changed");
        Slot destination = session.handler().slots.stream().filter(slot -> slot.inventory == world.client().player.getInventory()
            && slot.getIndex() < 36 && slot.canInsert(expected) && capacity(slot, expected) >= maximum)
            .min(Comparator.comparingInt(slot -> slot.getStack().isEmpty() ? 1 : 0))
            .orElseThrow(() -> new OperationFailure(FailureCode.NO_OPTION, "player has no space for shelter stock"));
        return new InventoryTransaction(session.handler().syncId, from.id, destination.id, item(expected), expected.getCount(),
            SlotActionType.PICKUP, maximum);
    }

    InventoryTransaction takeStackToHotbar(int containerSlot, ItemStack expected, int hotbar) {
        if (!session.container() || hotbar < 0 || hotbar > 8) throw new IllegalStateException("owned container and hotbar required");
        if (containerSlot < 0 || containerSlot >= containerContents().size()) throw new IllegalStateException("source slot missing");
        Slot from = session.handler().slots.get(containerSlot);
        Slot destination = session.playerSlot(hotbar);
        if (!ItemStack.areEqual(from.getStack(), expected) || !destination.getStack().isEmpty()) {
            throw new IllegalStateException("precise source changed or destination occupied");
        }
        return new InventoryTransaction(session.handler().syncId, from.id, destination.id, item(expected), expected.getCount(), SlotActionType.SWAP);
    }

    InventoryTransaction takeShulker(ShulkerSignature signature) {
        if (!session.enderChest()) throw new IllegalStateException("owned ender chest required");
        List<ItemStack> contents = containerContents();
        for (int i = 0; i < contents.size(); i++) if (signature.matches(contents.get(i))) return takeStack(i, contents.get(i));
        throw new IllegalStateException("expected shulker absent from ender chest");
    }

    InventoryTransaction storeShulker(ShulkerSignature signature) {
        if (!session.enderChest()) throw new IllegalStateException("owned ender chest required");
        return firstDeposit(signature::matches);
    }

    boolean containerCapacity(java.util.function.Predicate<ItemStack> filter) {
        if (!session.container()) return false;
        for (Slot from : session.handler().slots) if (from.inventory == world.client().player.getInventory() && !from.getStack().isEmpty() && filter.test(from.getStack())) {
            for (Slot to : session.handler().slots) if (to.inventory != from.inventory && to.canInsert(from.getStack()) && capacity(to, from.getStack()) > 0) return true;
        }
        return false;
    }

    ItemStack sourceStack(InventoryTransaction transaction) {
        if (!session.ready() || session.handler().syncId != transaction.syncId()) throw new IllegalStateException("transaction source handler changed");
        return session.handler().slots.get(transaction.fromSlot()).getStack().copy();
    }

    boolean playerSource(InventoryTransaction transaction) {
        if (!session.ready() || session.handler().syncId != transaction.syncId()) throw new IllegalStateException("transaction source handler changed");
        return session.handler().slots.get(transaction.fromSlot()).inventory == world.client().player.getInventory();
    }
}
