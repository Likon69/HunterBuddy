package com.hunterbuddy.behavior.hunter.journal.alerts;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HunterSendQueue {
    private static final Logger LOG = LoggerFactory.getLogger(HunterSendQueue.class);
    private final ThreadPoolExecutor executor;
    private final AtomicInteger dropped = new AtomicInteger();

    public HunterSendQueue(int capacity) {
        executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(capacity), HunterSendQueue::worker, (task, pool) -> drop());
    }

    public void offer(Runnable task) { executor.execute(() -> run(task)); }

    public int dropped() { return dropped.get(); }

    private void drop() { LOG.warn("[HB] alert queue full, {} dropped so far", dropped.incrementAndGet()); }

    private static void run(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException ex) {
            LOG.error("[HB] alert send failed", ex);
        }
    }

    private static Thread worker(Runnable task) {
        Thread thread = new Thread(task, "hunter-alerts");
        thread.setDaemon(true);
        return thread;
    }
}
