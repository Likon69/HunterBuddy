package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpMovement {
    private final Map<String, KeyMapping> keys;
    private final McpPositions positions;
    private final McpHeldKeys held;
    public McpMovement(McpPositions positions) {
        this.positions = positions;
        var options = Minecraft.getInstance().options;
        keys = Map.of("forward", options.keyUp, "back", options.keyDown, "left", options.keyLeft, "right", options.keyRight,
            "jump", options.keyJump, "sneak", options.keyShift, "sprint", options.keySprint);
        held = new McpHeldKeys((key, pressed) -> keys.get(key).setDown(pressed));
    }
    public CompletableFuture<JsonObject> move(JsonObject args) {
        McpInputs.only(args, "keys", "ticks");
        if (!args.has("keys") || !args.get("keys").isJsonArray()) throw new IllegalArgumentException("keys list required");
        List<String> pressed = new java.util.ArrayList<>();
        for (var key : args.getAsJsonArray("keys")) {
            boolean invalidMovementKey = !key.isJsonPrimitive() || !key.getAsJsonPrimitive().isString() || !keys.containsKey(key.getAsString());
            if (invalidMovementKey) throw new IllegalArgumentException("movement key not allowed");
            pressed.add(key.getAsString());
        }
        int ticks = (int) McpInputs.integer(args, "ticks", 1, 1, 100);
        if (Minecraft.getInstance().gui.screen() != null) throw new IllegalArgumentException("screen is open");
        clear();
        return held.start(pressed, ticks);
    }
    public void tick() {
        held.tick();
    }
    public void clear() {
        held.clear();
        keys.values().forEach(key -> key.setDown(false));
        var mc = Minecraft.getInstance();
        mc.options.keyUse.setDown(false); mc.options.keyAttack.setDown(false);
        if (mc.player != null && mc.gameMode != null) { if (mc.player.isUsingItem()) mc.gameMode.releaseUsingItem(mc.player);
            mc.gameMode.stopDestroyBlock(); }
    }
    public JsonObject look(JsonObject args) {
        McpInputs.only(args, "yaw", "pitch", "at");
        var player = Minecraft.getInstance().player;
        double yaw, pitch;
        if (args.has("at")) {
            if (args.has("yaw") || args.has("pitch") || !args.get("at").isJsonObject()) throw new IllegalArgumentException("choose at or angles");
            JsonObject at = args.getAsJsonObject("at"); McpInputs.only(at, "x", "y", "z");
            Vec3 delta = positions.vector(at, false).subtract(player.getEyePosition());
            yaw = Math.toDegrees(Math.atan2(-delta.x, delta.z));
            pitch = -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        } else {
            yaw = McpInputs.number(args, "yaw", player.getYRot()); pitch = McpInputs.number(args, "pitch", player.getXRot());
        }
        if (pitch < -90 || pitch > 90) throw new IllegalArgumentException("pitch out of range");
        player.setYRot((float) (yaw % 360)); player.setXRot((float) pitch);
        JsonObject result = new JsonObject(); result.addProperty("yaw", player.getYRot()); result.addProperty("pitch", player.getXRot()); return result;
    }
}
