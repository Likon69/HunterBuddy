package com.hunterbuddy.behavior.core.runtime;

import java.util.ArrayDeque;
import java.util.Deque;

public final class RestartBudget {
    private final Deque<Long> restarts = new ArrayDeque<>();

    public boolean tryRestart(long nowMs) {
        while (!restarts.isEmpty() && nowMs - restarts.peekFirst() >= 3_600_000) restarts.removeFirst();
        if (restarts.size() >= 3) return false;
        restarts.addLast(nowMs);
        return true;
    }

    public long waitMillis(long nowMs) {
        return restarts.size() < 3 ? 0 : Math.max(0, restarts.peekFirst() + 3_600_000 - nowMs);
    }

    public int count() {
        return restarts.size();
    }
}
