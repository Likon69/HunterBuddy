package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.HunterBuddyAddon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class EquipmentSwapLine {
    private EquipmentSwapLine() {}

    public static void write(String by, ItemStack from, ItemStack to) {
        com.hunterbuddy.behavior.mc.flight.FlightEvents.note("swap-" + by);
        HunterBuddyAddon.LOG.info("HunterBot EQUIPMENT_SWAP from=" + name(from) + " to=" + name(to) + " by=" + by);
    }

    private static String name(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }
}
