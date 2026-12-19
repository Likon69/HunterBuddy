package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.HunterBuddyAddon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class HotbarSwapLine {
    private HotbarSwapLine() {}

    public static String text(int from, int to, String moved, int movedCount, String displaced, int displacedCount, String by) {
        return "HOTBAR_SWAP from=" + from + " to=" + to + " moved=" + moved + "x" + movedCount
            + " displaced=" + displaced + "x" + displacedCount + " by=" + by;
    }

    public static void write(int from, int to, ItemStack moved, ItemStack displaced, String by) {
        HunterBuddyAddon.LOG.info(text(from, to, name(moved), moved.getCount(), name(displaced), displaced.getCount(), by));
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "empty" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }
}
