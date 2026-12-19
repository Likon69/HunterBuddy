package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public enum HunterSupplyKind {
    ENDER_CHESTS("ender chests", stack -> stack.is(Items.ENDER_CHEST)),
    CHESTPLATE("chestplate", GliderSwap::isChestPiece),
    ELYTRAS("elytras", stack -> GliderSwap.isGlider(stack) && !worn(stack) && FlightPlan.usableDurability(stack) > 0),
    LIGHTER("flint and steel", stack -> stack.is(Items.FLINT_AND_STEEL) && !stack.nextDamageWillBreak()),
    ROCKETS("rockets", Rockets::isPlain),
    FOOD("gaps", stack -> stack.is(Items.ENCHANTED_GOLDEN_APPLE)),
    TOTEMS("totems", stack -> stack.is(Items.TOTEM_OF_UNDYING)),
    OBSIDIAN("obsidian", stack -> stack.is(Items.OBSIDIAN));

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
        return (stack.getMaxDamage() - stack.getDamageValue()) * 100 < stack.getMaxDamage() * WORN_ELYTRA_PERCENT;
    }
}
