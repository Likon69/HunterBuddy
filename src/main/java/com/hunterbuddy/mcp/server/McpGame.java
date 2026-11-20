package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import net.minecraft.client.MinecraftClient;

import com.hunterbuddy.mcp.actions.McpBaritone;
import com.hunterbuddy.mcp.game.McpChat;
import com.hunterbuddy.mcp.hunter.McpHunterSettings;
import com.hunterbuddy.mcp.actions.McpInteractions;
import com.hunterbuddy.mcp.inventory.McpInventory;
import com.hunterbuddy.mcp.actions.McpMovement;
import com.hunterbuddy.mcp.world.McpWorld;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.game.McpPositions;
import com.hunterbuddy.mcp.tests.McpTests;

public final class McpGame implements AutoCloseable {
    public final McpControl control;
    public final McpMovement movement;
    public final McpInteractions interactions;
    public final McpInventory inventory;
    public final McpBaritone baritone;
    public final McpWorld world;
    public final McpChat chat;
    public final McpHunterSettings settings;
    public final McpServers servers;
    private final McpActionLog actionLog;
    private long tick;
    private java.util.concurrent.CompletableFuture<JsonObject> taking;
    private long takeDeadline;
    private java.util.concurrent.CompletableFuture<JsonObject> releasing;
    public McpGame(McpCoords coords, McpTests tests, java.util.function.UnaryOperator<String> secretFilter, McpConnectPolicy connectPolicy,
        java.util.function.Supplier<String> allowedServers) {
        actionLog = new McpActionLog(coords, () -> MinecraftClient.getInstance().world == null ? "unknown"
            : MinecraftClient.getInstance().world.getRegistryKey().getValue().toString(), secretFilter, HunterMcpBridge::testMark);
        McpPositions positions = new McpPositions(coords);
        movement = new McpMovement(positions); interactions = new McpInteractions(positions); baritone = new McpBaritone(positions);
        inventory = new McpInventory(positions, coords);
        world = new McpWorld(positions); chat = new McpChat(coords);
        control = new McpControl(new McpControl.Owner() {
            public boolean pause() { return HunterMcpBridge.controlPause(); }
            public void clear() {
                movement.clear();
                interactions.cancel();
                inventory.release(MinecraftClient.getInstance().world == null);
                if (control.taken()) baritone.stop(); else baritone.take();
            }
            public void resume() {
                if (!inventory.safeToResume()) throw new IllegalArgumentException("inventory cursor or confirmation pending: HunterBot remains paused");
                HunterMcpBridge.controlResume();
            }
            public void expired(String reason) { if (!reason.equals("requested")) HunterMcpBridge.testMark("MCP_ACTION tool=control_release reason=" + reason + " result=ok"); }
        }, System::nanoTime);
        settings = new McpHunterSettings(control, tests, coords);
        servers = new McpServers(connectPolicy, allowedServers);
        HunterMcpBridge.control(() -> control.taken() || McpBaritone.cleaning());
        meteordevelopment.meteorclient.MeteorClient.EVENT_BUS.subscribe(chat);
    }
    public java.util.concurrent.CompletableFuture<JsonObject> take(JsonObject args) {
        McpInputs.only(args);
        if (releasing != null && !releasing.isDone()) throw new IllegalArgumentException("control release pending");
        if (!MinecraftClient.getInstance().player.isAlive()) throw new IllegalArgumentException("player is dead");
        control.take();
        if (taking != null) return taking;
        if (HunterMcpBridge.controlReady()) return java.util.concurrent.CompletableFuture.completedFuture(controlState());
        takeDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        taking = new java.util.concurrent.CompletableFuture<>(); return taking;
    }
    public void requireReady() {
        if (!MinecraftClient.getInstance().player.isAlive()) throw new IllegalArgumentException("player is dead");
        if (releasing != null && !releasing.isDone()) throw new IllegalArgumentException("control release pending");
        if (taking != null || !HunterMcpBridge.controlReady()) throw new IllegalArgumentException("control settling: USER_PAUSE or inventory authority not ready");
    }
    public java.util.concurrent.CompletableFuture<JsonObject> release(JsonObject args) {
        McpInputs.only(args); cancelTake(); movement.clear(); interactions.cancel();
        if (releasing == null || releasing.isDone()) {
            releasing = new java.util.concurrent.CompletableFuture<>();
            var response = releasing;
            baritone.finishAfterStop(() -> {
                try { control.release("requested"); response.complete(controlState()); }
                catch (RuntimeException error) { response.completeExceptionally(error); }
            });
        }
        JsonObject pending = controlState(); pending.addProperty("state", "pending"); pending.addProperty("reason", "Baritone stop pending");
        return releasing.copy().completeOnTimeout(pending, 8, java.util.concurrent.TimeUnit.SECONDS);
    }
    private JsonObject controlState() {
        JsonObject state = new JsonObject(); state.addProperty("taken", control.taken()); state.addProperty("cleanupPending", McpBaritone.cleaning());
        if (McpBaritone.cleaning()) { state.addProperty("state", "pending"); state.addProperty("reason", "Baritone stop pending"); }
        return state;
    }
    public void tick() {
        tick++;
        var mc = MinecraftClient.getInstance();
        control.tick(mc.world != null && mc.player != null, mc.player != null && mc.player.isAlive());
        if (taking != null && !control.taken()) cancelTake();
        if (taking != null && HunterMcpBridge.controlReady()) { var response = taking; taking = null; response.complete(controlState()); }
        else if (taking != null && System.nanoTime() >= takeDeadline) {
            var response = taking; taking = null;
            try { control.release("take timeout"); response.completeExceptionally(new IllegalArgumentException("USER_PAUSE or inventory authority confirmation timeout")); }
            catch (RuntimeException error) { response.completeExceptionally(error); }
        }
        if (mc.world != null && mc.player != null) { movement.tick(); interactions.tick(() -> control.taken() && HunterMcpBridge.controlReady());
            inventory.tick(); baritone.tick(); world.tick(); }
    }
    public void disconnected() {
        cancelTake(); movement.clear(); interactions.cancel(); world.close(); chat.clear();
        try { baritone.finishAfterStop(() -> control.release("disconnected")); }
        finally { inventory.release(true); }
    }
    private void cancelTake() { if (taking != null) { var response = taking; taking = null; response.completeExceptionally(new IllegalArgumentException("control released")); } }
    public void failed() { if (control.taken()) { movement.clear(); interactions.cancel(); } }
    public void audit(String tool, JsonObject args, String response, Throwable failure) { actionLog.write(tool, args, response, failure); }
    public void close() {
        cancelTake(); movement.clear(); interactions.cancel(); world.close();
        try {
            baritone.finishAfterStop(() -> {
                try { control.release("module disabled"); }
                catch (RuntimeException error) { HunterMcpBridge.testMark("MCP_ACTION tool=control_release result=refused:" + error.getMessage()); }
            });
        } finally {
            inventory.closeService(); meteordevelopment.meteorclient.MeteorClient.EVENT_BUS.unsubscribe(chat);
            HunterMcpBridge.control(McpBaritone::cleaning);
        }
    }
}

