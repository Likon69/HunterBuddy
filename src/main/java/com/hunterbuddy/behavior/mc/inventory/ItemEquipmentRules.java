package com.hunterbuddy.behavior.mc.inventory;

import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;

public final class ItemEquipmentRules {
    public static final double TOOL_WEAR_THRESHOLD = 0.02;
    public static final double ELYTRA_WEAR_THRESHOLD = 0.05;
    private ItemEquipmentRules() {}

    public static boolean healthy(ItemStack stack) {
        return !stack.isEmpty() && (!stack.isDamageable()
            || remaining(stack) > (anyTool(stack) ? TOOL_WEAR_THRESHOLD : ELYTRA_WEAR_THRESHOLD));
    }

    public static double remaining(ItemStack stack) {
        return stack.getMaxDamage() == 0 ? 1 : 1.0 - (double) stack.getDamage() / stack.getMaxDamage();
    }

    public static boolean anyTool(ItemStack stack) {
        return stack.isIn(ItemTags.PICKAXES) || stack.isIn(ItemTags.SHOVELS) || stack.isIn(ItemTags.AXES) || stack.isIn(ItemTags.HOES)
            || stack.isIn(ItemTags.SWORDS);
    }
}
