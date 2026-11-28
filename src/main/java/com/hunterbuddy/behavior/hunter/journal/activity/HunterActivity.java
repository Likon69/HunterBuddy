package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

public record HunterActivity(String server, HunterDimension dimension, int world, long tick, String id,
                      String action, String reason, Target goal, Target next, List<String> lines, Mode mode, int coverage, Detail detail) {
    public enum Mode { FOLLOWING, LINE, CROSSING, RETURNING, WAITING }
    public static final int NO_COVERAGE = -1;

    public record Detail(String order, HunterOrderState orderState, String orderReason, String crossingWait, boolean landing) {
        public static final Detail NONE = new Detail(null, null, null, null, false);

        public static Detail of(String server, String order, String crossingWait, boolean landing) {
            HunterMapOrders.Note note = order == null ? null : HunterMapOrders.lastNote(server);
            return new Detail(order, note == null ? null : note.state(), note == null || note.reason().isEmpty() ? null : note.reason(), crossingWait, landing);
        }

        public boolean hasOrder() { return order != null; }
        public boolean hasCrossingWait() { return crossingWait != null; }
    }

    public static final String WHY = "Why: ";
    public static final String ORDER = "Order: ";
    public static final String SESSION = "Session: ";
    public static final String CROSSING_WAITS = "Crossing waits:";
    public static final HunterActivity WAITING = new HunterActivity("", null, 0, 0, "", "Waiting", null, null, null, List.of("Waiting"), Mode.WAITING, NO_COVERAGE);

    public static HunterActivity stopped(String server, String reason, String detail) {
        String why = (reason + " " + detail).trim();
        String action = "Stopped " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        return new HunterActivity(server, null, 0, 0, "", action, why, null, null, List.of(action, WHY + why), Mode.WAITING, NO_COVERAGE);
    }

    public record Target(double x, double z, String label) {
        public static Target block(BlockPos pos, String label) { return pos == null ? null : new Target((pos.getX() + 0.5) / 16, (pos.getZ() + 0.5) / 16, label); }
        public static Target cell(long cell, String label) { return new Target(HunterCell.x(cell) + 0.5, HunterCell.z(cell) + 0.5, label); }
    }

    public HunterActivity(String server, HunterDimension dimension, int world, long tick, String id, String action, String reason, Target goal, Target next,
                          List<String> lines, Mode mode, int coverage) {
        this(server, dimension, world, tick, id, action, reason, goal, next, lines, mode, coverage, Detail.NONE);
    }

    public HunterActivity { lines = List.copyOf(lines); detail = detail == null ? Detail.NONE : detail; }

    public boolean knownReason() { return reason != null && !reason.isBlank(); }

    public static HunterActivity current() {
        MinecraftClient client = MinecraftClient.getInstance();
        HunterActivity state = HunterJournal.get().activity();
        if (!HunterJournal.get().running() && HunterJournal.get().stopped() != null) return withReport(HunterJournal.get().stopped());
        if (!HunterJournal.get().running()) return queuedOrder(client);
        return client.world == null || client.player == null || System.identityHashCode(client.world) != state.world() ? WAITING : state;
    }

    private static HunterActivity queuedOrder(MinecraftClient client) {
        if (client.world == null) return WAITING;
        String server = HunterWorldSession.serverOf(client);
        if (!HunterMapOrders.goPending(server) || HunterMapOrders.last(server) == null) return WAITING;
        return new HunterActivity(server, null, 0, 0, "", "Waiting", null, null, null, List.of("Waiting", ORDER + HunterMapOrders.last(server)), Mode.WAITING, NO_COVERAGE,
            Detail.of(server, HunterMapOrders.last(server), null, false));
    }

    private static HunterActivity withReport(HunterActivity stopped) {
        String order = HunterMapOrders.last(stopped.server());
        List<String> lines = new ArrayList<>(stopped.lines());
        if (order != null) lines.add(1, ORDER + order);
        lines.add(HunterJournal.get().tally().line());
        return new HunterActivity(stopped.server(), stopped.dimension(), stopped.world(), stopped.tick(), stopped.id(), stopped.action(), stopped.reason(), null, null, lines, Mode.WAITING, NO_COVERAGE,
            Detail.of(stopped.server(), order, null, false));
    }

    public static HunterActivity current(String server) {
        HunterActivity state = current();
        return state.server().equals(server) ? state : WAITING;
    }
}
