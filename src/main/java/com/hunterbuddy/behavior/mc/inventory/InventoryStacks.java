package com.hunterbuddy.behavior.mc.inventory;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class InventoryStacks {
    private InventoryStacks() {
    }

    static int matchingCount(ItemStack stack, ItemStack expected) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, expected) ? stack.getCount() : 0;
    }

    static int capacity(Slot slot, ItemStack stack) {
        ItemStack present = slot.getItem();
        return present.isEmpty() ? slot.getMaxStackSize(stack)
            : ItemStack.isSameItemSameComponents(present, stack) ? Math.max(0, slot.getMaxStackSize(stack) - present.getCount()) : 0;
    }

    static String item(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    static boolean matches(ItemStack stack, String id, int count) {
        return stack.getCount() == count && item(stack).equals(id);
    }
}
