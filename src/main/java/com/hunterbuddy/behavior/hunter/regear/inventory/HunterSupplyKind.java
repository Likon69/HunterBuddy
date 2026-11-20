package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public enum HunterSupplyKind {
    ENDER_CHESTS("ender chests", stack -> stack.isOf(Items.ENDER_CHEST)),
    CHESTPLATE("chestplate", GliderSwap::isChestPiece),
    ELYTRAS("elytras", stack -> GliderSwap.isGlider(stack) && !worn(stack) && FlightPlan.usableDurability(stack) > 0),
    LIGHTER("flint and steel", stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse()),
    ROCKETS("rockets", Rockets::isPlain),
    FOOD("gaps", stack -> stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)),
    TOTEMS("totems", stack -> stack.isOf(Items.TOTEM_OF_UNDYING)),
    OBSIDIAN("obsidian", stack -> stack.isOf(Items.OBSIDIAN));

    static final int WORN_ELYTRA_PERCENT = 30;

    public final String label;
    public final Predicate<ItemStack> filter;

    HunterSupplyKind(String label, Predicate<ItemStack> filter) {
        this.label = label;
        this.filter = filter;
    }

    static boolean wornElytra(ItemStack stack) {
        return GliderSwap.isGlider(stack) && worn(stack);
    }

    private static boolean worn(ItemStack stack) {
        return (stack.getMaxDamage() - stack.getDamage()) * 100 < stack.getMaxDamage() * WORN_ELYTRA_PERCENT;
    }
}
