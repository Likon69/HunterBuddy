package com.hunterbuddy.behavior.hunter.journal.activity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;

final class HunterSentMovement {
    private static final int KEPT = 24;
    private final Deque<String> sent = new ArrayDeque<>();

    void subscribe() { MeteorClient.EVENT_BUS.subscribe(this); }

    void unsubscribe() { MeteorClient.EVENT_BUS.unsubscribe(this); }

    @EventHandler
    private void onSent(PacketEvent.Sent event) {
        String text = null;
        if (event.packet instanceof ServerboundMovePlayerPacket packet) {
            text = "move " + (packet.hasPosition() ? "pos " : "") + (packet.hasRotation() ? "look " : "") + packet.getX(Double.NaN) + "," + packet.getY(Double.NaN) + ","
                + packet.getZ(Double.NaN) + " yaw=" + packet.getYRot(Float.NaN) + " pitch=" + packet.getXRot(Float.NaN) + " g=" + (packet.isOnGround() ? 1 : 0)
                + " hc=" + (packet.horizontalCollision() ? 1 : 0);
        } else if (event.packet instanceof ServerboundPlayerInputPacket packet) {
            var keys = packet.input();
            text = "input " + (keys.forward() ? "W" : "") + (keys.backward() ? "S" : "") + (keys.left() ? "A" : "") + (keys.right() ? "D" : "")
                + (keys.jump() ? "J" : "") + (keys.shift() ? "C" : "") + (keys.sprint() ? "R" : "");
        } else if (event.packet instanceof ServerboundPlayerCommandPacket packet) {
            text = "command " + packet.getAction();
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
        if (event.packet instanceof ClientboundPlayerPositionPacket packet) {
            var position = packet.change().position();
            var player = Minecraft.getInstance().player;
            var relatives = packet.relatives();
            double x = player != null && relative(relatives, "X") ? player.getX() + position.x : position.x;
            double y = player != null && relative(relatives, "Y") ? player.getY() + position.y : position.y;
            double z = player != null && relative(relatives, "Z") ? player.getZ() + position.z : position.z;
            text = "S2C-correction raw=" + position.x + "," + position.y + "," + position.z + " yaw=" + packet.change().yRot() + " pitch=" + packet.change().xRot()
                + " relatives=" + relatives + " effective=" + x + "," + y + "," + z + " teleportId=" + packet.id();
        } else if (event.packet instanceof ClientboundBlockUpdatePacket packet) {
            var player = Minecraft.getInstance().player;
            if (player != null && packet.getPos().closerThan(player.blockPosition(), 5)) {
                text = "S2C-block " + packet.getPos().toShortString() + "=" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(packet.getBlockState().getBlock()).getPath();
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
