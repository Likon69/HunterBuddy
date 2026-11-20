package com.hunterbuddy.mcp.inventory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.resource.ResourceArbiter;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpInventory {
    private final InventoryBridge bridge;
    private final ResourceArbiter leases = new ResourceArbiter();
    private final McpClickGuard guard = new McpClickGuard();
    private final McpPositions positions;
    private final McpCoords coords;
    private Lease lease;
    private CompletableFuture<JsonObject> pending;
    private InventoryBridge.ManualTicket ticket;
    private BlockPos opening;
    private long deadline;
    public McpInventory(McpPositions positions, McpCoords coords) {
        this.positions = positions; this.coords = coords;
        bridge = com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.inventory();
    }
    private void lease() {
        if (lease == null) lease = leases.request("mcp:inventory", Set.of(Resource.INVENTORY, Resource.SCREEN, Resource.INTERACT,
            Resource.LOOK)).orElseThrow(() -> new IllegalArgumentException("inventory lease unavailable"));
    }
    public JsonObject inventory(JsonObject args) {
        McpInputs.only(args); guard.observed(); bridge.manualRead();
        var mc = MinecraftClient.getInstance();
        JsonArray slots = new JsonArray();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            JsonObject item = McpItems.describe(mc.player.getInventory().getStack(i), i);
            Integer screenSlot = null;
            for (var slot : mc.player.currentScreenHandler.slots) if (slot.inventory == mc.player.getInventory() && slot.getIndex() == i) { screenSlot = slot.id; break; }
            item.addProperty("screenSlot", screenSlot); slots.add(item);
        }
        JsonObject result = new JsonObject(); result.add("slots", slots); result.addProperty("selected", mc.player.getInventory().getSelectedSlot());
        result.add("offhand", McpItems.describe(mc.player.getOffHandStack(), 40));
        JsonArray armor = new JsonArray();
        for (var slot : java.util.List.of(net.minecraft.entity.EquipmentSlot.FEET, net.minecraft.entity.EquipmentSlot.LEGS,
            net.minecraft.entity.EquipmentSlot.CHEST, net.minecraft.entity.EquipmentSlot.HEAD)) {
            JsonObject item = McpItems.describe(mc.player.getEquippedStack(slot), 36 + slot.getEntitySlotId()); item.addProperty("equipmentSlot", slot.name()); armor.add(item); }
        result.add("armor", armor); return safe(result);
    }
    public JsonObject screen(JsonObject args) { McpInputs.only(args); guard.observed(); bridge.manualRead(); return snapshot(); }
    private JsonObject snapshot() {
        var mc = MinecraftClient.getInstance();
        JsonObject result = new JsonObject();
        result.addProperty("screen", screenType(mc));
        result.addProperty("title", mc.currentScreen == null ? "" : mc.currentScreen.getTitle().getString());
        result.addProperty("syncId", mc.player.currentScreenHandler.syncId);
        result.addProperty("authority", bridge.status());
        JsonArray slots = new JsonArray();
        for (var slot : mc.player.currentScreenHandler.slots) slots.add(McpItems.describe(slot.getStack(), slot.id));
        result.add("slots", slots); result.add("cursor", McpItems.describe(mc.player.currentScreenHandler.getCursorStack(), -1)); return safe(result);
    }
    private JsonObject safe(JsonObject result) { return coords.sanitize(result, positions.dimension()).getAsJsonObject(); }
    public CompletableFuture<JsonObject> open(JsonObject args) {
        McpInputs.only(args, "x", "y", "z");
        if (pending != null) throw new IllegalArgumentException("inventory operation pending");
        BlockPos pos = positions.block(args, false);
        if (!positions.loaded(pos)) throw new IllegalArgumentException("not loaded");
        lease();
        var mc = MinecraftClient.getInstance();
        var delta = pos.toCenterPos().subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
        mc.crosshairTarget = mc.player.raycast(mc.player.getBlockInteractionRange(), 1, false);
        if (!bridge.open(pos, lease)) throw new IllegalArgumentException("container open refused: loaded reachable chest required");
        opening = pos; deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5); pending = new CompletableFuture<>(); return pending;
    }
    public CompletableFuture<JsonObject> click(JsonObject args) {
        McpInputs.only(args, "slot", "button", "mode", "hotbar", "confirm"); guard.require();
        if (pending != null) throw new IllegalArgumentException("inventory operation pending");
        lease();
        var mc = MinecraftClient.getInstance();
        if (!bridge.isOurs() && !(mc.currentScreen == null ? bridge.claimPlayer(lease)
            : bridge.claimManualScreen(lease))) throw new IllegalArgumentException("inventory authority unavailable");
        int slot = (int) McpInputs.integer(args, "slot", -1, 0, mc.player.currentScreenHandler.slots.size() - 1);
        String mode = McpInputs.text(args, "mode", "pickup");
        SlotActionType action = switch (mode) { case "pickup" -> SlotActionType.PICKUP; case "quick_move" -> SlotActionType.QUICK_MOVE;
            case "swap" -> SlotActionType.SWAP; default -> throw new IllegalArgumentException("slot mode not allowed"); };
        if (action == SlotActionType.SWAP && !args.has("hotbar")) throw new IllegalArgumentException("missing hotbar");
        int button = action == SlotActionType.SWAP ? (int) McpInputs.integer(args, "hotbar", -1, 0, 8) : (int) McpInputs.integer(args, "button", 0, 0, 1);
        boolean protectedItem = McpItems.protectedItem(mc.player.currentScreenHandler.slots.get(slot).getStack())
            || McpItems.protectedItem(mc.player.currentScreenHandler.getCursorStack())
            || action == SlotActionType.SWAP && McpItems.protectedItem(mc.player.getInventory().getStack(button));
        McpPermissions.confirm(protectedItem, McpInputs.flag(args, "confirm"));
        ticket = bridge.manualClick(slot, button, action, lease, System.currentTimeMillis());
        deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(3); pending = new CompletableFuture<>(); return pending;
    }
    public JsonObject close(JsonObject args) {
        McpInputs.only(args); lease();
        if (pending != null || !bridge.close()) throw new IllegalArgumentException("screen close refused: pending transaction or cursor");
        return snapshot();
    }
    public void tick() {
        try { advance(); }
        catch (RuntimeException error) {
            if (pending == null) throw error;
            var response = pending; pending = null; opening = null; ticket = null; guard.timeout(); response.completeExceptionally(error);
        }
    }
    private void advance() {
        if (pending == null) return;
        if (opening != null && bridge.at(opening)) finish(snapshot());
        else if (ticket != null && ticket.confirmed()) { JsonObject result = snapshot(); result.addProperty("state", "confirmed"); finish(result); }
        else if (ticket != null && ticket.failed()) { guard.timeout(); JsonObject result = new JsonObject(); result.addProperty("state", "unconfirmed"); finish(result); }
        else if (System.nanoTime() >= deadline) {
            JsonObject result = new JsonObject(); result.addProperty("state", "unconfirmed");
            if (ticket != null) guard.timeout();
            else bridge.retryOpen();
            finish(result);
        }
    }
    private void finish(JsonObject result) { var response = pending; pending = null; opening = null; ticket = null; response.complete(result); }
    public void release(boolean worldLost) {
        if (lease == null && pending == null) return;
        if (pending != null) { var response = pending; pending = null; guard.timeout();
            response.completeExceptionally(new IllegalArgumentException("inventory control released")); }
        opening = null; ticket = null;
        if (worldLost) bridge.worldLost(); else if (safeToResume()) bridge.stopManual(lease);
        if (lease != null) { leases.release(lease); lease = null; }
    }
    public boolean safeToResume() {
        var mc = MinecraftClient.getInstance();
        return mc.player == null || !bridge.transactionPending() && mc.player.currentScreenHandler.getCursorStack().isEmpty();
    }
    public void closeService() { release(MinecraftClient.getInstance().world == null); }

    private String screenType(MinecraftClient mc) {
        if (mc.currentScreen == null) {
            return "none";
        }
        if (mc.currentScreen instanceof InventoryScreen) {
            return "inventory";
        }
        return mc.currentScreen instanceof HandledScreen<?> ? "container" : "other";
    }

}
