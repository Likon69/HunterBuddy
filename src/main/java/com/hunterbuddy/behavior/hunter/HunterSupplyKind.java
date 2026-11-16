package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public enum HunterSupplyKind {
    ENDER_CHESTS("ender chests", stack -> stack.isOf(Items.ENDER_CHEST)),
    CHESTPLATE("chestplate", GliderSwap::isChestPiece),
    ELYTRAS("elytras", stack -> GliderSwap.isGlider(stack) && stack.getMaxDamage() - stack.getDamage() > 64),
    LIGHTER("flint and steel", stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse()),
    ROCKETS("rockets", Rockets::isPlain),
    FOOD("gaps", stack -> stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)),
    TOTEMS("totems", stack -> stack.isOf(Items.TOTEM_OF_UNDYING)),
    OBSIDIAN("obsidian", stack -> stack.isOf(Items.OBSIDIAN));

    final String label;
    final Predicate<ItemStack> filter;

    HunterSupplyKind(String label, Predicate<ItemStack> filter) {
        this.label = label;
        this.filter = filter;
    }
}
