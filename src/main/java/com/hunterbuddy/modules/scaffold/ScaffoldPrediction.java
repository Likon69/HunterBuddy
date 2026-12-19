package com.hunterbuddy.modules.scaffold;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

final class ScaffoldPrediction {
    private record Pending(ClientLevel world, int sequence, long deadline) { }
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();

    void sent(ClientLevel world, int sequence) {
        if (sequence < 0) return;
        Minecraft mc = Minecraft.getInstance();
        var entry = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        long latency = entry == null ? 200 : Math.max(0, entry.getLatency());
        pending.addLast(new Pending(world, sequence, System.nanoTime() + Math.max(1000, latency * 4 + 250) * 1_000_000));
    }

    void reconcile() {
        long now = System.nanoTime();
        while (!pending.isEmpty() && pending.getFirst().deadline() <= now) finish(pending.removeFirst());
    }

    void clear() {
        while (!pending.isEmpty()) finish(pending.removeFirst());
    }

    private void finish(Pending prediction) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level == prediction.world()) prediction.world().handleBlockChangedAck(prediction.sequence());
    }
}
