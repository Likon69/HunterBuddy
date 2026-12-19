package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

public final class McpItems {
    private McpItems() {}
    public static boolean protectedItem(ItemStack stack) {
        return McpProtectedItems.protectedItem(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.isEnchanted());
    }
    public static JsonObject describe(ItemStack stack, int slot) {
        JsonObject result = new JsonObject();
        result.addProperty("slot", slot); result.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()); result.addProperty("count", stack.getCount());
        result.addProperty("remainingDurability", stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : null);
        JsonArray enchantments = new JsonArray();
        for (var entry : stack.getEnchantments().entrySet()) {
            JsonObject enchant = new JsonObject(); enchant.addProperty("id", entry.getKey().unwrapKey().map(key -> key.identifier().toString()).orElse("unknown"));
                enchant.addProperty("level", entry.getIntValue()); enchantments.add(enchant);
        }
        result.add("enchantments", enchantments);
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock) result.addProperty("name", stack.getHoverName().getString());
        return result;
    }
}
