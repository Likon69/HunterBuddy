package com.hunterbuddy.behavior.mc.inventory;

import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;

final class InventoryStacks {
    private InventoryStacks() {
    }

    static int matchingCount(ItemStack stack, ItemStack expected) {
        return !stack.isEmpty() && ItemStack.areItemsAndComponentsEqual(stack, expected) ? stack.getCount() : 0;
    }

    static int capacity(Slot slot, ItemStack stack) {
        ItemStack present = slot.getStack();
        return present.isEmpty() ? slot.getMaxItemCount(stack)
            : ItemStack.areItemsAndComponentsEqual(present, stack) ? Math.max(0, slot.getMaxItemCount(stack) - present.getCount()) : 0;
    }

    static String item(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).toString();
    }

    static boolean matches(ItemStack stack, String id, int count) {
        return stack.getCount() == count && item(stack).equals(id);
    }
}
