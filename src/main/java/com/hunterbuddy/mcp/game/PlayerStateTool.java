package com.hunterbuddy.mcp.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class PlayerStateTool implements McpTool {
    private final McpClientThread client;
    private final McpCoords coords;
    public PlayerStateTool(McpClientThread client, McpCoords coords) { this.client = client; this.coords = coords; }
    public String name() { return "player_state"; }
    public String description() { return "Read player position, vitals, flight state and flight supplies."; }
    public JsonObject inputSchema() { return McpInputs.schema("{}"); }
    public String call(JsonObject args) throws Exception {
        McpInputs.only(args);
        return client.world(this::state);
    }
    private String state() {
        var player = MinecraftClient.getInstance().player;
        var world = MinecraftClient.getInstance().world;
        if (player == null || world == null) throw new IllegalArgumentException("no player");
        String dimension = McpDimension.key(world.getRegistryKey().getValue().toString());
        JsonObject result = new JsonObject();
        result.addProperty("dimension", dimension);
        result.add("position", coords.position(dimension, player.getX(), player.getY(), player.getZ()));
        result.addProperty("health", player.getHealth());
        result.addProperty("hunger", player.getHungerManager().getFoodLevel());
        result.addProperty("gliding", player.isGliding());
        ItemStack worn = player.getEquippedStack(EquipmentSlot.CHEST);
        result.add("wornElytra", elytra(worn));
        JsonArray spares = new JsonArray();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(Items.ELYTRA)) spares.add(elytra(stack));
        }
        result.add("spareElytras", spares);
        result.addProperty("rockets", count(Items.FIREWORK_ROCKET));
        result.addProperty("obsidian", count(Items.OBSIDIAN));
        result.addProperty("totems", count(Items.TOTEM_OF_UNDYING));
        return result.toString();
    }
    private JsonObject elytra(ItemStack stack) {
        JsonObject result = new JsonObject();
        result.addProperty("present", stack.isOf(Items.ELYTRA));
        result.addProperty("remainingDurability", stack.isOf(Items.ELYTRA) ? stack.getMaxDamage() - stack.getDamage() : 0);
        return result;
    }
    private int count(Item item) {
        var player = MinecraftClient.getInstance().player;
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) count += stack.getCount();
        }
        return count;
    }
}
