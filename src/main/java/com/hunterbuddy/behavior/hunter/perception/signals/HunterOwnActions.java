package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class HunterOwnActions {
    public enum Action { DROP, MINE, ATTACK, USE, OPEN, CLOSE }
    static final long ACTION_LEAD_MS = 250;
    private final Deque<HunterSignalCapture> actions = new ArrayDeque<>();
    private final Set<UUID> ownEntities = new LinkedHashSet<>();
    private HunterSignalCapture container;

    public void record(HunterSignalCapture capture) {
        if (capture.entity() != null && capture.own()) {
            remember(capture.entity());
        }
        if (capture.action() == Action.CLOSE) container = null;
        else if (capture.action() == Action.OPEN) container = capture;
        if (capture.action() != null) {
            actions.addLast(capture);
            while (actions.size() > 512) actions.removeFirst();
        }
    }

    public boolean suppress(HunterSignalCapture capture, HunterSignalPolicy policy) {
        if (capture.own() || capture.entity() != null && ownEntities.contains(capture.entity())) return true;
        return suppress(new HunterSignal(capture.kind(), capture.x(), capture.y(), capture.z(), capture.seenAt(), ChunkEra.UNSEEN), policy);
    }

    public boolean suppress(HunterSignal signal, HunterSignalPolicy policy) {
        if (signal.kind() == HunterSignal.Kind.CONTAINER_OPEN && container != null && distance(signal, container) <= 2) return true;
        for (HunterSignalCapture action : actions) {
            long elapsed = signal.seenAt() - action.seenAt();
            if (elapsed < -ACTION_LEAD_MS || elapsed > policy.ownMs()) continue;
            if (signal.kind() == HunterSignal.Kind.CONTAINER_OPEN) {
                if (action.action() == Action.OPEN && distance(signal, action) <= 2) return true;
                continue;
            }
            if (action.action() == Action.OPEN || action.action() == Action.CLOSE) continue;
            if (action.action() == Action.DROP && signal.kind() != HunterSignal.Kind.ITEM) continue;
            if (distance(signal, action) <= policy.ownRadius()) return true;
        }
        return false;
    }

    private double distance(HunterSignal signal, HunterSignalCapture action) {
        return Math.sqrt(Math.pow(signal.x() - action.x(), 2) + Math.pow(signal.y() - action.y(), 2) + Math.pow(signal.z() - action.z(), 2));
    }

    public void prune(long oldestPending, HunterSignalPolicy policy) {
        actions.removeIf(action -> action.seenAt() < oldestPending - policy.ownMs());
    }

    public void clear() { actions.clear(); ownEntities.clear(); container = null; }

    public void remember(UUID entity) {
        if (entity == null) return;
        ownEntities.remove(entity);
        ownEntities.add(entity);
        while (ownEntities.size() > 4096) ownEntities.remove(ownEntities.iterator().next());
    }
}
