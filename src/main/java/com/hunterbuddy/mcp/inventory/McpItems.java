package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.item.ItemStack;
import net.minecraft.item.BlockItem;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.registry.Registries;

public final class McpItems {
    private McpItems() {}
    public static boolean protectedItem(ItemStack stack) {
        return McpProtectedItems.protectedItem(Registries.ITEM.getId(stack.getItem()).toString(), stack.hasEnchantments());
    }
    public static JsonObject describe(ItemStack stack, int slot) {
        JsonObject result = new JsonObject();
        result.addProperty("slot", slot); result.addProperty("item", Registries.ITEM.getId(stack.getItem()).toString()); result.addProperty("count", stack.getCount());
        result.addProperty("remainingDurability", stack.isDamageable() ? stack.getMaxDamage() - stack.getDamage() : null);
        JsonArray enchantments = new JsonArray();
        for (var entry : stack.getEnchantments().getEnchantmentEntries()) {
            JsonObject enchant = new JsonObject(); enchant.addProperty("id", entry.getKey().getKey().map(key -> key.getValue().toString()).orElse("unknown"));
                enchant.addProperty("level", entry.getIntValue()); enchantments.add(enchant);
        }
        result.add("enchantments", enchantments);
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock) result.addProperty("name", stack.getName().getString());
        return result;
    }
}
