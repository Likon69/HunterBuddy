package com.hunterbuddy.behavior.hunter.journal.activity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.client.MinecraftClient;

final class HunterSentMovement {
    private static final int KEPT = 24;
    private final Deque<String> sent = new ArrayDeque<>();

    void subscribe() { MeteorClient.EVENT_BUS.subscribe(this); }

    void unsubscribe() { MeteorClient.EVENT_BUS.unsubscribe(this); }

    @EventHandler
    private void onSent(PacketEvent.Sent event) {
        String text = null;
        if (event.packet instanceof PlayerMoveC2SPacket packet) {
            text = "move " + (packet.changesPosition() ? "pos " : "") + (packet.changesLook() ? "look " : "") + packet.getX(Double.NaN) + "," + packet.getY(Double.NaN) + ","
                + packet.getZ(Double.NaN) + " yaw=" + packet.getYaw(Float.NaN) + " pitch=" + packet.getPitch(Float.NaN) + " g=" + (packet.isOnGround() ? 1 : 0)
                + " hc=" + (packet.horizontalCollision() ? 1 : 0);
        } else if (event.packet instanceof PlayerInputC2SPacket packet) {
            var keys = packet.input();
            text = "input " + (keys.forward() ? "W" : "") + (keys.backward() ? "S" : "") + (keys.left() ? "A" : "") + (keys.right() ? "D" : "")
                + (keys.jump() ? "J" : "") + (keys.sneak() ? "C" : "") + (keys.sprint() ? "R" : "");
        } else if (event.packet instanceof ClientCommandC2SPacket packet) {
            text = "command " + packet.getMode();
        }
        if (text == null) return;
        synchronized (sent) {
            if (sent.size() == KEPT) sent.removeFirst();
            sent.addLast(text);
        }
    }

    @EventHandler
    private void onReceived(PacketEvent.Receive event) {
        String text = null;
        if (event.packet instanceof PlayerPositionLookS2CPacket packet) {
            var position = packet.change().position();
            var player = MinecraftClient.getInstance().player;
            var relatives = packet.relatives();
            double x = player != null && relative(relatives, "X") ? player.getX() + position.x : position.x;
            double y = player != null && relative(relatives, "Y") ? player.getY() + position.y : position.y;
            double z = player != null && relative(relatives, "Z") ? player.getZ() + position.z : position.z;
            text = "S2C-correction raw=" + position.x + "," + position.y + "," + position.z + " yaw=" + packet.change().yaw() + " pitch=" + packet.change().pitch()
                + " relatives=" + relatives + " effective=" + x + "," + y + "," + z + " teleportId=" + packet.teleportId();
        } else if (event.packet instanceof BlockUpdateS2CPacket packet) {
            var player = MinecraftClient.getInstance().player;
            if (player != null && packet.getPos().isWithinDistance(player.getBlockPos(), 5)) {
                text = "S2C-block " + packet.getPos().toShortString() + "=" + net.minecraft.registry.Registries.BLOCK.getId(packet.getState().getBlock()).getPath();
            }
        }
        if (text == null) return;
        synchronized (sent) {
            if (sent.size() == KEPT) sent.removeFirst();
            sent.addLast(text);
        }
    }

    private static boolean relative(java.util.Set<?> relatives, String axis) {
        return relatives.stream().anyMatch(flag -> flag.toString().equals(axis) || (flag instanceof Enum<?> value && value.name().equals(axis)));
    }

    List<String> take() {
        synchronized (sent) {
            List<String> copy = List.copyOf(sent);
            sent.clear();
            return copy;
        }
    }
}
