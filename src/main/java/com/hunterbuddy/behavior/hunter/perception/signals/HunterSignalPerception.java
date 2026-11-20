package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public final class HunterSignalPerception implements AutoCloseable {
    public record Batch(int session, HunterDimension dimension, List<HunterSignal> signals) {}
    private final HunterOwnActions actions = new HunterOwnActions();
    private final ArrayBlockingQueue<Batch> results;
    private final ThreadPoolExecutor worker;
    private final AtomicLong dropped = new AtomicLong();
    private final Consumer<String> log;
    private int session = -1;

    public HunterSignalPerception(int capacity, Consumer<String> log) {
        this.log = log;
        results = new ArrayBlockingQueue<>(capacity);
        worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(capacity), task -> {
            Thread thread = new Thread(task, "hunter-signals");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void capture(HunterSignalCapture capture, HunterSignalPolicy policy) {
        submit(() -> {
            if (!bind(capture.session())) return;
            actions.record(capture);
            if (capture.kind() == null) return;
            if (actions.suppress(capture, policy)) { actions.remember(capture.entity()); return; }
            Set<UUID> ids = capture.entity() == null ? Set.of() : Set.of(capture.entity());
            publish(new Batch(capture.session(), capture.dimension(), List.of(new HunterSignal(capture.kind(), capture.x(), capture.y(),
                capture.z(), capture.seenAt(), ChunkEra.UNSEEN, 1, ids, capture.note()))));
        });
    }

    public void prune(long oldestPending, HunterSignalPolicy policy) { submit(() -> actions.prune(oldestPending, policy)); }

    public void chunks(int session, HunterDimension dimension, List<HunterSignal> signals, HunterSignalPolicy policy) {
        if (signals.isEmpty()) return;
        submit(() -> {
            if (bind(session)) publish(new Batch(session, dimension, signals.stream().filter(signal -> !actions.suppress(signal, policy)).toList()));
        });
    }

    private boolean bind(int next) {
        if (next < session) return false;
        if (next != session) { session = next; actions.clear(); }
        return true;
    }

    private void submit(Runnable task) {
        try {
            worker.execute(() -> {
                try { task.run(); }
                catch (RuntimeException ex) { dropped.incrementAndGet(); log.accept("HunterBot SIGNAL_DROPPED reason=" + ex.getMessage()); }
            });
        } catch (RejectedExecutionException ex) { dropped.incrementAndGet(); }
    }

    private void publish(Batch batch) { if (!batch.signals().isEmpty() && !results.offer(batch)) dropped.incrementAndGet(); }

    public void drain(int limit, Consumer<Batch> receiver) {
        for (int i = 0; i < limit; i++) {
            Batch batch = results.poll();
            if (batch == null) return;
            receiver.accept(batch);
        }
    }

    public long dropped() { return dropped.get(); }
    @Override
    public void close() { worker.shutdownNow(); results.clear(); }
}
