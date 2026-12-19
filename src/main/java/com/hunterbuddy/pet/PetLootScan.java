package com.hunterbuddy.pet;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class PetLootScan {
    private PetLootScan() {
    }

    public static boolean storage(AbstractContainerMenu handler) {
        return handler instanceof ChestMenu || handler instanceof ShulkerBoxMenu;
    }

    public static boolean holdsValuables(AbstractContainerMenu handler, Container player) {
        for (Slot slot : handler.slots) {
            if (slot.container == player) continue;
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && PetLoot.valuable(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())) return true;
        }
        return false;
    }
}
