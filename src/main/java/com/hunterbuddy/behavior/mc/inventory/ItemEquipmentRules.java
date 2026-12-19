package com.hunterbuddy.behavior.mc.inventory;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

public final class ItemEquipmentRules {
    public static final double TOOL_WEAR_THRESHOLD = 0.02;
    public static final double ELYTRA_WEAR_THRESHOLD = 0.05;
    private ItemEquipmentRules() {}

    public static boolean healthy(ItemStack stack) {
        return !stack.isEmpty() && (!stack.isDamageableItem()
            || remaining(stack) > (anyTool(stack) ? TOOL_WEAR_THRESHOLD : ELYTRA_WEAR_THRESHOLD));
    }

    public static double remaining(ItemStack stack) {
        return stack.getMaxDamage() == 0 ? 1 : 1.0 - (double) stack.getDamageValue() / stack.getMaxDamage();
    }

    public static boolean anyTool(ItemStack stack) {
        return stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.HOES)
            || stack.is(ItemTags.SWORDS);
    }
}
