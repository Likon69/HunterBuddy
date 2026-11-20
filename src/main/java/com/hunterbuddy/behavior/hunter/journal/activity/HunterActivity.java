package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

public record HunterActivity(String server, HunterDimension dimension, int world, long tick, String id,
                      String action, String reason, Target goal, Target next, List<String> lines) {
    public static final HunterActivity WAITING = new HunterActivity("", null, 0, 0, "", "Waiting", "unknown", null, null,
        List.of("Waiting", "Goal: unknown", "Next: unknown"));

    public record Target(double x, double z, String label) {
        public static Target block(BlockPos pos, String label) { return pos == null ? null : new Target((pos.getX() + 0.5) / 16, (pos.getZ() + 0.5) / 16, label); }
        public static Target cell(long cell, String label) { return new Target(HunterCell.x(cell) + 0.5, HunterCell.z(cell) + 0.5, label); }
    }

    public HunterActivity { lines = List.copyOf(lines); }

    public static HunterActivity current() {
        MinecraftClient client = MinecraftClient.getInstance();
        HunterActivity state = HunterJournal.get().activity();
        return !HunterJournal.get().running() || client.world == null || client.player == null
            || System.identityHashCode(client.world) != state.world() ? WAITING : state;
    }

    public static HunterActivity current(String server) {
        HunterActivity state = current();
        return state.server().equals(server) ? state : WAITING;
    }
}
