package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import net.minecraft.world.item.ItemStack;

public record HunterSupplyTake(HunterSupplyKind kind, int slot, ItemStack stack, int count) {
    boolean partial() { return count < stack.getCount(); }

    InventoryTransaction transaction(InventoryBridge inventory) {
        return partial() ? inventory.takeStackUpTo(slot, stack, count) : inventory.takeStack(slot, stack);
    }
}
