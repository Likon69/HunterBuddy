package com.hunterbuddy.behavior.mc.inventory;

import java.util.Objects;
import net.minecraft.world.inventory.ContainerInput;

public record InventoryTransaction(int syncId, int fromSlot, int toSlot, String expectedItemId,
                                   int expectedCount, ContainerInput action, int transferCount) {
    public InventoryTransaction(int syncId, int fromSlot, int toSlot, String expectedItemId,
                                int expectedCount, ContainerInput action) {
        this(syncId, fromSlot, toSlot, expectedItemId, expectedCount, action, 0);
    }
    public InventoryTransaction {
        Objects.requireNonNull(expectedItemId);
        Objects.requireNonNull(action);
        if (syncId < 0 || fromSlot < 0 || toSlot < 0 || expectedItemId.isBlank() || expectedCount < 0) {
            throw new IllegalArgumentException("invalid inventory transaction");
        }
        if (action != ContainerInput.SWAP && action != ContainerInput.PICKUP && action != ContainerInput.QUICK_MOVE) {
            throw new IllegalArgumentException("only validated SWAP, PICKUP and QUICK_MOVE transactions are supported");
        }
        if (transferCount < 0 || transferCount > 0 && (action != ContainerInput.PICKUP
            || transferCount >= expectedCount)) throw new IllegalArgumentException("bounded pickup must transfer part of a nonempty stack");
        if (expectedCount == 0 && action != ContainerInput.SWAP) throw new IllegalArgumentException("empty source is supported only for SWAP");
    }
}
