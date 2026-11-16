package com.hunterbuddy.behavior.hunter;

import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

record HunterActivity(String server, HunterDimension dimension, int world, long tick, String id,
                      String action, String reason, Target goal, Target next, List<String> lines) {
    static final HunterActivity WAITING = new HunterActivity("", null, 0, 0, "", "Waiting", "unknown", null, null,
        List.of("Waiting", "Goal: unknown", "Next: unknown"));

    record Target(double x, double z, String label) {
        static Target block(BlockPos pos, String label) { return pos == null ? null : new Target((pos.getX() + 0.5) / 16, (pos.getZ() + 0.5) / 16, label); }
        static Target cell(long cell, String label) { return new Target(HunterCell.x(cell) + 0.5, HunterCell.z(cell) + 0.5, label); }
    }

    HunterActivity { lines = List.copyOf(lines); }

    static HunterActivity current() {
        MinecraftClient client = MinecraftClient.getInstance();
        HunterActivity state = HunterJournal.get().activity();
        return !HunterJournal.get().running() || client.world == null || client.player == null
            || System.identityHashCode(client.world) != state.world() ? WAITING : state;
    }

    static HunterActivity current(String server) {
        HunterActivity state = current();
        return state.server().equals(server) ? state : WAITING;
    }
}
