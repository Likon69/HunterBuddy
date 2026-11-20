package com.hunterbuddy.behavior.core.engine;

import java.util.ArrayDeque;
import java.util.Deque;

final class EnginePending {
    private final Deque<Runnable> queue = new ArrayDeque<>();

    void addLast(Runnable work) {
        queue.addLast(work);
    }

    void clear() {
        queue.clear();
    }

    boolean isEmpty() {
        return queue.isEmpty();
    }

    Runnable removeFirst() {
        return queue.removeFirst();
    }
}
