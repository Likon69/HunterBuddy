package com.hunterbuddy.mcp.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.mcp.server.McpClientThread;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
        var player = Minecraft.getInstance().player;
        var world = Minecraft.getInstance().level;
        if (player == null || world == null) throw new IllegalArgumentException("no player");
        String dimension = McpDimension.key(world.dimension().identifier().toString());
        JsonObject result = new JsonObject();
        result.addProperty("dimension", dimension);
        result.add("position", coords.position(dimension, player.getX(), player.getY(), player.getZ()));
        result.addProperty("health", player.getHealth());
        result.addProperty("hunger", player.getFoodData().getFoodLevel());
        result.addProperty("gliding", player.isFallFlying());
        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
        result.add("wornElytra", elytra(worn));
        JsonArray spares = new JsonArray();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.ELYTRA)) spares.add(elytra(stack));
        }
        result.add("spareElytras", spares);
        result.addProperty("rockets", count(Items.FIREWORK_ROCKET));
        result.addProperty("obsidian", count(Items.OBSIDIAN));
        result.addProperty("totems", count(Items.TOTEM_OF_UNDYING));
        return result.toString();
    }
    private JsonObject elytra(ItemStack stack) {
        JsonObject result = new JsonObject();
        result.addProperty("present", stack.is(Items.ELYTRA));
        result.addProperty("remainingDurability", stack.is(Items.ELYTRA) ? stack.getMaxDamage() - stack.getDamageValue() : 0);
        return result;
    }
    private int count(Item item) {
        var player = Minecraft.getInstance().player;
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }
}
