package com.hunterbuddy.mcp.actions;

import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.BlockItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpInteractions {
    private final McpPositions positions;
    private final McpPendingUse pendingUse = new McpPendingUse(System::nanoTime);
    public McpInteractions(McpPositions positions) { this.positions = positions; }
    public JsonObject hotbar(JsonObject args) {
        McpInputs.only(args, "slot");
        int slot = (int) McpInputs.integer(args, "slot", -1, 0, 8);
        var mc = MinecraftClient.getInstance();
        mc.player.getInventory().setSelectedSlot(slot);
        return ok();
    }
    public java.util.concurrent.CompletableFuture<JsonObject> use(JsonObject args) {
        McpInputs.only(args, "x", "y", "z", "face", "confirm", "expect");
        if (pendingUse.active()) throw new IllegalArgumentException("use already pending");
        var mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null) throw new IllegalArgumentException("screen is open");
        var held = mc.player.getMainHandStack();
        String expected = McpItemEffects.expected(net.minecraft.registry.Registries.ITEM.getId(held.getItem()).toString(), held.getItem() instanceof BlockItem,
            held.contains(DataComponentTypes.CONSUMABLE));
        McpItemEffects.require(expected, McpInputs.flag(args, "confirm"), McpInputs.text(args, "expect", ""));
        if (args.has("x") || args.has("y") || args.has("z")) {
            BlockPos pos = positions.block(args, false);
            if (!positions.loaded(pos)) throw new IllegalArgumentException("not loaded");
            Direction face;
            try { face = Direction.valueOf(McpInputs.text(args, "face", "up").toUpperCase(java.util.Locale.ROOT)); }
            catch (IllegalArgumentException error) { throw new IllegalArgumentException("invalid face"); }
            Vec3d point = pos.toCenterPos().add(Vec3d.of(face.getVector()).multiply(0.5));
            if (mc.player.getEyePos().distanceTo(point) > mc.player.getBlockInteractionRange()) throw new IllegalArgumentException("not aimed at target block");
            var player = mc.player; var world = mc.world; var stack = held.copy(); int selected = player.getInventory().getSelectedSlot();
            if (mc.getCameraEntity() != player) throw new IllegalArgumentException("not aimed at target block");
            return pendingUse.start(() -> {
                Vec3d delta = point.subtract(player.getEyePos());
                player.setYaw((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                player.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
            }, () -> {
                if (mc.player != player || mc.world != world || !player.isAlive() || mc.currentScreen != null) throw new IllegalArgumentException("use context changed");
                if (mc.getCameraEntity() != player) throw new IllegalArgumentException("not aimed at target block");
                if (selected != player.getInventory().getSelectedSlot() || !net.minecraft.item.ItemStack.areEqual(stack,
                    player.getMainHandStack())) throw new IllegalArgumentException("held item changed");
                if (!positions.loaded(pos)) throw new IllegalArgumentException("not loaded");
                mc.gameRenderer.updateCrosshairTarget(1);
                var ray = mc.crosshairTarget;
                return McpBlockAim.interact(ray, pos, face, player.getEyePos(), player.getBlockInteractionRange(), hit -> {
                    if (!mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit).isAccepted()) throw new IllegalArgumentException("use refused");
                    return ok();
                });
            });
        } else if (!mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND).isAccepted()) throw new IllegalArgumentException("use refused");
        return java.util.concurrent.CompletableFuture.completedFuture(ok());
    }
    public JsonObject attack(JsonObject args) {
        McpInputs.only(args, "confirm"); McpPermissions.confirm(true, McpInputs.flag(args, "confirm"));
        var mc = MinecraftClient.getInstance();
        if (mc.crosshairTarget instanceof EntityHitResult hit) {
            if (hit.getEntity() instanceof net.minecraft.entity.player.PlayerEntity) throw new IllegalArgumentException("player attack refused");
            if (mc.player.distanceTo(hit.getEntity()) > mc.player.getEntityInteractionRange()) throw new IllegalArgumentException("out of reach");
            mc.interactionManager.attackEntity(mc.player, hit.getEntity());
        } else if (mc.crosshairTarget instanceof BlockHitResult hit) {
            if (!positions.loaded(hit.getBlockPos()) || mc.player.getEyePos().distanceTo(hit.getPos()) > mc.player.getBlockInteractionRange()) throw new
                IllegalArgumentException("out of reach");
            if (!mc.interactionManager.attackBlock(hit.getBlockPos(), hit.getSide())) throw new IllegalArgumentException("attack refused");
        } else throw new IllegalArgumentException("no attack target");
        mc.player.swingHand(Hand.MAIN_HAND); return ok();
    }
    public JsonObject swap(JsonObject args) {
        McpInputs.only(args);
        MinecraftClient.getInstance().getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.SWAP_ITEM_WITH_OFFHAND,
            BlockPos.ORIGIN, Direction.DOWN));
        return ok();
    }
    public void tick(java.util.function.BooleanSupplier controlled) {
        if (!pendingUse.active()) return;
        try { if (!controlled.getAsBoolean()) pendingUse.cancel("control not ready"); else pendingUse.tick(); }
        catch (RuntimeException error) { pendingUse.fail(error); }
    }
    public void cancel() { pendingUse.cancel("use released"); }
    private static JsonObject ok() { JsonObject result = new JsonObject(); result.addProperty("state", "ok"); return result; }
}
