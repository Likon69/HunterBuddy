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

final class HunterSentMovement {
    private static final int KEPT = 24;
    private final Deque<String> sent = new ArrayDeque<>();

    void subscribe() { MeteorClient.EVENT_BUS.subscribe(this); }

    void unsubscribe() { MeteorClient.EVENT_BUS.unsubscribe(this); }

    @EventHandler
    private void onSent(PacketEvent.Sent event) {
        String text = null;
        if (event.packet instanceof PlayerMoveC2SPacket packet) {
            text = String.format(Locale.ROOT, "move %s%s%.2f,%.2f,%.2f g=%d", packet.changesPosition() ? "pos " : "", packet.changesLook() ? "look " : "",
                packet.getX(Double.NaN), packet.getY(Double.NaN), packet.getZ(Double.NaN), packet.isOnGround() ? 1 : 0);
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

    List<String> take() {
        synchronized (sent) {
            List<String> copy = List.copyOf(sent);
            sent.clear();
            return copy;
        }
    }
}
