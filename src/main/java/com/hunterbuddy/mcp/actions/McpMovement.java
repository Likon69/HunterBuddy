package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.math.Vec3d;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpMovement {
    private final Map<String, KeyBinding> keys;
    private final McpPositions positions;
    private final McpHeldKeys held;
    public McpMovement(McpPositions positions) {
        this.positions = positions;
        var options = MinecraftClient.getInstance().options;
        keys = Map.of("forward", options.forwardKey, "back", options.backKey, "left", options.leftKey, "right", options.rightKey,
            "jump", options.jumpKey, "sneak", options.sneakKey, "sprint", options.sprintKey);
        held = new McpHeldKeys((key, pressed) -> keys.get(key).setPressed(pressed));
    }
    public CompletableFuture<JsonObject> move(JsonObject args) {
        McpInputs.only(args, "keys", "ticks");
        if (!args.has("keys") || !args.get("keys").isJsonArray()) throw new IllegalArgumentException("keys list required");
        List<String> pressed = new java.util.ArrayList<>();
        for (var key : args.getAsJsonArray("keys")) {
            boolean invalidMovementKey = (!key.isJsonPrimitive() || !key.getAsJsonPrimitive().isString() || !keys.containsKey(key.getAsString()));
            if (invalidMovementKey) throw new IllegalArgumentException("movement key not allowed");
            pressed.add(key.getAsString());
        }
        int ticks = (int) McpInputs.integer(args, "ticks", 1, 1, 100);
        if (MinecraftClient.getInstance().currentScreen != null) throw new IllegalArgumentException("screen is open");
        clear();
        return held.start(pressed, ticks);
    }
    public void tick() {
        held.tick();
    }
    public void clear() {
        held.clear();
        keys.values().forEach(key -> key.setPressed(false));
        var mc = MinecraftClient.getInstance();
        mc.options.useKey.setPressed(false); mc.options.attackKey.setPressed(false);
        if (mc.player != null && mc.interactionManager != null) { if (mc.player.isUsingItem()) mc.interactionManager.stopUsingItem(mc.player);
            mc.interactionManager.cancelBlockBreaking(); }
    }
    public JsonObject look(JsonObject args) {
        McpInputs.only(args, "yaw", "pitch", "at");
        var player = MinecraftClient.getInstance().player;
        double yaw, pitch;
        if (args.has("at")) {
            if (args.has("yaw") || args.has("pitch") || !args.get("at").isJsonObject()) throw new IllegalArgumentException("choose at or angles");
            JsonObject at = args.getAsJsonObject("at"); McpInputs.only(at, "x", "y", "z");
            Vec3d delta = positions.vector(at, false).subtract(player.getEyePos());
            yaw = Math.toDegrees(Math.atan2(-delta.x, delta.z));
            pitch = -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        } else {
            yaw = McpInputs.number(args, "yaw", player.getYaw()); pitch = McpInputs.number(args, "pitch", player.getPitch());
        }
        if (pitch < -90 || pitch > 90) throw new IllegalArgumentException("pitch out of range");
        player.setYaw((float) (yaw % 360)); player.setPitch((float) pitch);
        JsonObject result = new JsonObject(); result.addProperty("yaw", player.getYaw()); result.addProperty("pitch", player.getPitch()); return result;
    }
}
