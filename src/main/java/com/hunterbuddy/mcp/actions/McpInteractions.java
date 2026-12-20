package com.hunterbuddy.mcp.actions;

import com.hunterbuddy.util.HandSwing;
import com.google.gson.JsonObject;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.mcp.game.McpPositions;

public final class McpInteractions {
    private final McpPositions positions;
    private final McpPendingUse pendingUse = new McpPendingUse(System::nanoTime);
    public McpInteractions(McpPositions positions) { this.positions = positions; }
    public JsonObject hotbar(JsonObject args) {
        McpInputs.only(args, "slot");
        int slot = (int) McpInputs.integer(args, "slot", -1, 0, 8);
        var mc = Minecraft.getInstance();
        mc.player.getInventory().setSelectedSlot(slot);
        return ok();
    }
    public java.util.concurrent.CompletableFuture<JsonObject> use(JsonObject args) {
        McpInputs.only(args, "x", "y", "z", "face", "confirm", "expect");
        if (pendingUse.active()) throw new IllegalArgumentException("use already pending");
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) throw new IllegalArgumentException("screen is open");
        var held = mc.player.getMainHandItem();
        String expected = McpItemEffects.expected(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).toString(), held.getItem() instanceof BlockItem,
            held.has(DataComponents.CONSUMABLE));
        McpItemEffects.require(expected, McpInputs.flag(args, "confirm"), McpInputs.text(args, "expect", ""));
        if (args.has("x") || args.has("y") || args.has("z")) {
            BlockPos pos = positions.block(args, false);
            if (!positions.loaded(pos)) throw new IllegalArgumentException("not loaded");
            Direction face;
            try { face = Direction.valueOf(McpInputs.text(args, "face", "up").toUpperCase(java.util.Locale.ROOT)); }
            catch (IllegalArgumentException error) { throw new IllegalArgumentException("invalid face"); }
            Vec3 point = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5));
            if (mc.player.getEyePosition().distanceTo(point) > mc.player.blockInteractionRange()) throw new IllegalArgumentException("not aimed at target block");
            var player = mc.player; var world = mc.level; var stack = held.copy(); int selected = player.getInventory().getSelectedSlot();
            if (mc.getCameraEntity() != player) throw new IllegalArgumentException("not aimed at target block");
            return pendingUse.start(() -> {
                Vec3 delta = point.subtract(player.getEyePosition());
                player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
            }, () -> {
                if (mc.player != player || mc.level != world || !player.isAlive() || mc.gui.screen() != null) throw new IllegalArgumentException("use context changed");
                if (mc.getCameraEntity() != player) throw new IllegalArgumentException("not aimed at target block");
                if (selected != player.getInventory().getSelectedSlot() || !net.minecraft.world.item.ItemStack.matches(stack,
                    player.getMainHandItem())) throw new IllegalArgumentException("held item changed");
                if (!positions.loaded(pos)) throw new IllegalArgumentException("not loaded");
                mc.pick(1);
                var ray = mc.hitResult;
                return McpBlockAim.interact(ray, pos, face, player.getEyePosition(), player.blockInteractionRange(), hit -> {
                    if (!mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit).consumesAction()) throw new IllegalArgumentException("use refused");
                    return ok();
                });
            });
        } else if (!mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND).consumesAction()) throw new IllegalArgumentException("use refused");
        return java.util.concurrent.CompletableFuture.completedFuture(ok());
    }
    public JsonObject attack(JsonObject args) {
        McpInputs.only(args, "confirm"); McpPermissions.confirm(true, McpInputs.flag(args, "confirm"));
        var mc = Minecraft.getInstance();
        if (mc.hitResult instanceof EntityHitResult hit) {
            if (hit.getEntity() instanceof net.minecraft.world.entity.player.Player) throw new IllegalArgumentException("player attack refused");
            if (mc.player.distanceTo(hit.getEntity()) > mc.player.entityInteractionRange()) throw new IllegalArgumentException("out of reach");
            mc.gameMode.attack(mc.player, hit.getEntity());
        } else if (mc.hitResult instanceof BlockHitResult hit) {
            if (!positions.loaded(hit.getBlockPos()) || mc.player.getEyePosition().distanceTo(hit.getLocation()) > mc.player.blockInteractionRange()) throw new
                IllegalArgumentException("out of reach");
            if (!mc.gameMode.startDestroyBlock(hit.getBlockPos(), hit.getDirection())) throw new IllegalArgumentException("attack refused");
        } else throw new IllegalArgumentException("no attack target");
        HandSwing.attack(mc.player, InteractionHand.MAIN_HAND); return ok();
    }
    public JsonObject swap(JsonObject args) {
        McpInputs.only(args);
        Minecraft.getInstance().getConnection().send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
            BlockPos.ZERO, Direction.DOWN));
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
