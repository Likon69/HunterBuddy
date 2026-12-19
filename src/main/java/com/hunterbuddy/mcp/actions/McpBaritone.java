package com.hunterbuddy.mcp.actions;

import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalBlock;
import baritone.api.pathing.goals.GoalXZ;
import baritone.api.utils.interfaces.IGoalRenderPos;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpBaritone {
    private static final BaritoneBridge BRIDGE = new BaritoneBridge();
    private static final java.util.Set<McpBaritone> CLOSING = new java.util.HashSet<>();
    private static boolean cleanupRegistered;
    private final BaritoneBridge bridge = BRIDGE;
    private final McpPositions positions;
    private final McpBaritoneFlags flags;
    private boolean owned;
    private boolean pausedByMcp;
    private long started;
    private Runnable afterStop;
    public McpBaritone(McpPositions positions) {
        this.positions = positions;
        if (!cleanupRegistered) {
            cleanupRegistered = true;
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(ignored -> {
                for (McpBaritone service : java.util.Set.copyOf(CLOSING)) {
                    try { service.stop(); CLOSING.remove(service); service.afterStop.run(); }
                    catch (RuntimeException error) { if (!CLOSING.contains(service)) com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.testMark(
                        "MCP_ACTION tool=control_release result=refused:cleanup " + error.getClass().getSimpleName()); }
                }
            });
        }
        flags = new McpBaritoneFlags(new McpBaritoneFlags.Access() {
            public boolean get(String name) { return name.equals("allowBreak") ? bridge.settings().allowBreak.value : bridge.settings().allowPlace.value; }
            public void set(String name, boolean value) { if (name.equals("allowBreak")) bridge.settings().allowBreak.value = value;
                else bridge.settings().allowPlace.value = value; }
        });
    }
    public static boolean readOnly(JsonObject args) { String action = McpInputs.text(args, "action", "status"); return action.equals("status") || action.equals("settings_get"); }
    public JsonObject call(JsonObject args) {
        McpInputs.only(args, "action", "x", "y", "z", "allow_break", "allow_place", "confirm", "name", "value");
        String action = McpInputs.text(args, "action", "status");
        switch (action) {
            case "status": return status();
            case "settings_get": return settings(args);
            case "settings_set": set(args); break;
            case "stop": stopRequest(); break;
            case "pause": bridge.pause(true); pausedByMcp = true; break;
            case "resume": bridge.pause(false); pausedByMcp = false; break;
            case "goal", "goto", "elytra":
                BlockPos target = positions.block(args, true);
                if (action.equals("elytra") && !bridge.elytraAvailable()) throw new IllegalArgumentException("Baritone elytra unavailable");
                if (bridge.elytraActive()) throw new IllegalArgumentException("stop existing Baritone flight first");
                Goal goal = args.has("y") ? new GoalBlock(target) : new GoalXZ(target.getX(), target.getZ());
                if (action.equals("goal")) { bridge.setGoal(goal); owned = true; started = System.nanoTime(); break; }
                flags.begin(McpInputs.flag(args, "allow_break"), McpInputs.flag(args, "allow_place"), McpInputs.flag(args, "confirm"));
                try {
                    bridge.pause(false);
                    pausedByMcp = false;
                    if (action.equals("elytra")) bridge.flyTo(target); else bridge.start(goal);
                    owned = true; started = System.nanoTime();
                } catch (RuntimeException error) { flags.restore(); throw error; }
                break;
            default: throw new IllegalArgumentException("Baritone action not allowed");
        }
        return status();
    }
    private JsonObject settings(JsonObject args) {
        JsonObject values = new JsonObject();
        if (args.has("name")) { String name = McpInputs.text(args, "name", null); McpPermissions.baritone(name); values.add(name,
            new com.google.gson.Gson().toJsonTree(setting(name).value)); }
        else for (String name : McpPermissions.BARITONE) {
            try { values.add(name, new com.google.gson.Gson().toJsonTree(setting(name).value)); }
            catch (IllegalArgumentException error) { values.add(name, JsonNull.INSTANCE); }
        }
        return values;
    }
    private baritone.api.Settings.Setting<?> setting(String name) {
        McpPermissions.baritone(name);
        try { return (baritone.api.Settings.Setting<?>) bridge.settings().getClass().getField(name).get(bridge.settings()); }
        catch (ReflectiveOperationException error) { throw new IllegalArgumentException("Baritone setting unavailable: " + name); }
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void set(JsonObject args) {
        String name = McpInputs.text(args, "name", null); var setting = setting(name);
        if (!args.has("value") || !args.get("value").isJsonPrimitive()) throw new IllegalArgumentException("setting value required");
        var value = args.getAsJsonPrimitive("value"); Object converted;
        if (setting.value instanceof Boolean) {
            if (!value.isBoolean()) throw new IllegalArgumentException("boolean value required"); converted = value.getAsBoolean();
        } else if (setting.value instanceof Number number) {
            double numeric = McpInputs.number(args, "value", 0);
            if (numeric < 0) throw new IllegalArgumentException("negative setting value refused");
            if (number instanceof Integer) converted = value.getAsBigDecimal().intValueExact();
            else if (number instanceof Long) converted = value.getAsBigDecimal().longValueExact();
            else if (number instanceof Float) converted = (float) numeric;
            else converted = numeric;
        } else throw new IllegalArgumentException("Baritone setting type not allowed");
        ((baritone.api.Settings.Setting) setting).value = converted;
    }
    public JsonObject status() {
        var snapshot = bridge.capture(); JsonObject result = new JsonObject();
        result.addProperty("available", snapshot.available()); result.addProperty("pathing", snapshot.pathing()); result.addProperty("pathLength", bridge.pathLength());
        result.addProperty("failures", bridge.failures()); result.addProperty("lastPathEvent", snapshot.lastPathEvent());
        String event = snapshot.lastPathEvent(); result.addProperty("lastStopReason",
            event.contains("CANCEL") || event.contains("FAIL") || event.contains("AT_GOAL") ? event : null);
        result.addProperty("elytraActive", bridge.elytraActive()); result.addProperty("ownedByMcp", owned || cleaning()); result.addProperty("cleanupPending", cleaning());
        Goal goal = bridge.goal();
        if (goal instanceof IGoalRenderPos rendered) {
            BlockPos pos = rendered.getGoalPos(); JsonObject target = positions.json(Vec3.atCenterOf(pos));
            var player = Minecraft.getInstance().player;
            if (goal instanceof GoalXZ) { target.remove("y"); result.addProperty("distance", Math.hypot(player.getX() - pos.getX(), player.getZ() - pos.getZ())); }
            else result.addProperty("distance", player.position().distanceTo(Vec3.atCenterOf(pos)));
            result.add("goal", target);
        }
        else result.add("goal", JsonNull.INSTANCE);
        BlockPos flight = bridge.elytraDestination(); result.add("elytraDestination", flight == null ? JsonNull.INSTANCE : positions.json(Vec3.atCenterOf(flight)));
        return result;
    }
    public void tick() {
        if (!owned || System.nanoTime() - started < java.util.concurrent.TimeUnit.SECONDS.toNanos(1)) return;
        var state = bridge.capture();
        if (!state.pathing() && !state.goalActive() && !state.calcInProgress() && !state.elytraActive()) { flags.restore(); owned = false; }
    }
    public void take() {
        if (!CLOSING.isEmpty()) throw new IllegalArgumentException("previous MCP Baritone stop pending");
        if (bridge.capture().available()) { bridge.pause(false); if (!bridge.cancel()) throw new IllegalArgumentException("Baritone cancel pending"); bridge.clearInputs(); }
    }
    public void stop() {
        if (pausedByMcp) { bridge.pause(false); pausedByMcp = false; }
        if (owned) {
            boolean cancelled = bridge.cancel(); bridge.clearInputs();
            if (!cancelled) throw new IllegalArgumentException("Baritone cancel pending");
            owned = false;
        }
        flags.restore();
    }
    private void stopRequest() {
        if (pausedByMcp) { bridge.pause(false); pausedByMcp = false; }
        if (bridge.capture().available()) {
            boolean cancelled = bridge.cancel(); bridge.clearInputs();
            if (!cancelled) throw new IllegalArgumentException("Baritone cancel pending");
        }
        owned = false; flags.restore();
    }
    public static boolean cleaning() { return !CLOSING.isEmpty(); }
    public void finishAfterStop(Runnable done) {
        if (CLOSING.contains(this)) { Runnable previous = afterStop; afterStop = () -> { try { previous.run(); } finally { done.run(); } }; return; }
        try { stop(); done.run(); }
        catch (IllegalArgumentException error) {
            if (!owned) throw error;
            afterStop = done; CLOSING.add(this);
        }
    }
}
