package com.hunterbuddy.behavior.hunter.memory.regions;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

final class HunterSelectionReadProbe {
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private final String kind;
    private final int asked;
    private final Consumer<String> log;
    private final AtomicInteger files = new AtomicInteger();
    private final long queuedAt = System.nanoTime();
    private long startedAt;

    HunterSelectionReadProbe(String kind, int asked, int queued, int active, Consumer<String> log) {
        this.kind = kind;
        this.asked = asked;
        this.log = log;
        log.accept("HunterBot SELECTION_READ_QUEUED kind=" + kind + " ids=" + asked + " queue=" + queued + " active=" + active);
    }

    IntConsumer fileRead() { return ignored -> files.incrementAndGet(); }

    <T> T measure(ToIntFunction<T> found, Supplier<T> read) {
        startedAt = System.nanoTime();
        log.accept("HunterBot SELECTION_READ_STARTED kind=" + kind + " waitedMs=" + (startedAt - queuedAt) / NANOS_PER_MILLI);
        try {
            T result = read.get();
            log.accept("HunterBot SELECTION_READ_DONE kind=" + kind + " readMs=" + elapsedMs() + " files=" + files.get() + " found=" + found.applyAsInt(result) + "/" + asked);
            return result;
        } catch (RuntimeException ex) {
            log.accept("HunterBot SELECTION_READ_FAILED kind=" + kind + " readMs=" + elapsedMs() + " files=" + files.get() + " reason=" + ex);
            throw ex;
        }
    }

    private long elapsedMs() { return (System.nanoTime() - startedAt) / NANOS_PER_MILLI; }
}
