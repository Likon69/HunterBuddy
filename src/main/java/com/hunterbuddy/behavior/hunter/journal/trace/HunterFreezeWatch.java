package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.Consumer;

public final class HunterFreezeWatch {
    private static final long STALL_MILLIS = 2000;
    private static final long REPEAT_MILLIS = 5000;
    private static final long POLL_MILLIS = 1000;
    private static final int MAX_FRAMES = 60;
    private static final String RENDER_THREAD = "Render thread";
    private final Consumer<String> log;
    private Thread watcher;
    private volatile boolean running;

    public HunterFreezeWatch(Consumer<String> log) { this.log = log; }

    public synchronized void start() {
        if (running) return;
        running = true;
        watcher = new Thread(this::watch, "hunter-freeze-watch");
        watcher.setDaemon(true);
        watcher.start();
    }

    public synchronized void stop() {
        running = false;
        if (watcher != null) watcher.interrupt();
        watcher = null;
    }

    private void watch() {
        long lastReport = Long.MIN_VALUE;
        while (running) {
            try { Thread.sleep(POLL_MILLIS); }
            catch (InterruptedException ex) { return; }
            long stalled = HunterTickClock.expected() ? HunterTickClock.millisSinceTick() : 0;
            if (stalled < STALL_MILLIS) { lastReport = Long.MIN_VALUE; continue; }
            long now = System.nanoTime();
            if (lastReport != Long.MIN_VALUE && (now - lastReport) / 1_000_000 < REPEAT_MILLIS) continue;
            lastReport = now;
            report(stalled);
        }
    }

    private void report(long stalled) {
        for (var entry : Thread.getAllStackTraces().entrySet()) {
            if (!RENDER_THREAD.equals(entry.getKey().getName())) continue;
            StackTraceElement[] frames = entry.getValue();
            log.accept("FREEZE_STACK ms=" + stalled + " frames=" + frames.length + (frames.length > MAX_FRAMES ? " shown=" + MAX_FRAMES : ""));
            for (int at = 0; at < Math.min(frames.length, MAX_FRAMES); at++) log.accept("FREEZE_FRAME " + frames[at]);
            return;
        }
        log.accept("FREEZE_STACK ms=" + stalled + " thread=missing");
    }
}
