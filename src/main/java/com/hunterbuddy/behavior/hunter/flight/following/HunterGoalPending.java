package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;

final class HunterGoalPending {
    static final int LONG_TICKS = 100;

    interface Probe {
        boolean launched(BlockPos destination);

        boolean completed(BlockPos destination);

        double distance(BlockPos destination);

        boolean grounded();
    }

    private record Held(BlockPos position, long sentTick) {}

    private final Consumer<String> log;
    private BlockPos seen;
    private long seenSince;
    private Held held;
    private long began = -1;
    private boolean inRange;
    private boolean completed;
    private boolean touchedDown;
    private boolean released;
    private boolean longLogged;

    HunterGoalPending(Consumer<String> log) { this.log = log; }

    void watch(long tick, BlockPos destinationBeforeSettling) {
        if (destinationBeforeSettling == null) return;
        if (seen == null || !seen.equals(destinationBeforeSettling)) {
            seen = destinationBeforeSettling.toImmutable();
            seenSince = tick;
        }
    }

    void pending(long tick, String reason, BlockPos destinationBeforeSettling, BlockPos settled, Probe probe) {
        if (began < 0) {
            began = tick;
            inRange = completed = touchedDown = released = longLogged = false;
            held = destinationBeforeSettling == null ? null : new Held(destinationBeforeSettling.toImmutable(), seenSince);
            log.accept("GOAL_PENDING begin reason=" + reason + " kept=" + (held != null) + (held == null ? "" : " dest=" + held.position().toShortString()
                + " sentTicksAgo=" + (tick - held.sentTick()) + " launched=" + probe.launched(held.position())));
        }
        long elapsed = tick - began;
        if (held != null) {
            if (!inRange && probe.distance(held.position()) <= BaritoneElytraTo.ARRIVAL_RANGE) {
                inRange = true;
                log.accept("GOAL_PENDING in-range ticks=" + elapsed);
            }
            if (!completed && probe.completed(held.position())) {
                completed = true;
                log.accept("GOAL_PENDING elytra-completed ticks=" + elapsed);
            }
            if (!released && settled == null && destinationBeforeSettling != null) {
                released = true;
                log.accept("GOAL_PENDING released ticks=" + elapsed + " elytraCompleted=" + completed + " touchdown=" + (touchedDown || probe.grounded()));
            }
        }
        if (!touchedDown && probe.grounded()) {
            touchedDown = true;
            log.accept("GOAL_PENDING touchdown ticks=" + elapsed + " elytraCompleted=" + completed + " released=" + released);
        }
        if (!longLogged && elapsed >= LONG_TICKS) {
            longLogged = true;
            log.accept("GOAL_PENDING long ticks=" + elapsed + " elytraCompleted=" + completed + " touchdown=" + touchedDown + " released=" + released);
        }
    }

    void resolved(long tick, String by) {
        if (began < 0) return;
        log.accept("GOAL_PENDING end by=" + by + " ticks=" + (tick - began) + " elytraCompleted=" + completed + " touchdown=" + touchedDown + " released=" + released);
        began = -1;
        held = null;
    }
}
