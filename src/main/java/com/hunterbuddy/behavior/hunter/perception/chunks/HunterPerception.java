package com.hunterbuddy.behavior.hunter.perception.chunks;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class HunterPerception implements AutoCloseable {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-perception");
        thread.setDaemon(true);
        return thread;
    });
    private final Deque<CompletableFuture<HunterChunkClassifier.Observation>> pending = new ArrayDeque<>();
    private final HunterChunkClassifier classifier = new HunterChunkClassifier();

    public boolean full(int bound) { return pending.size() >= bound; }

    public void submit(HunterChunkSnapshot snapshot, int sections) {
        pending.addLast(CompletableFuture.supplyAsync(() -> classifier.classify(snapshot, sections), worker));
    }

    public void drain(int limit, Consumer<HunterChunkClassifier.Observation> receiver, Consumer<String> log) {
        for (int count = 0; count < limit && !pending.isEmpty() && pending.peekFirst().isDone(); count++) {
            try { receiver.accept(pending.removeFirst().join()); }
            catch (RuntimeException ex) { log.accept("HunterBot CHUNK_DROPPED reason=" + ex.getMessage()); }
        }
    }

    @Override
    public void close() {
        for (var future : pending) future.cancel(false);
        pending.clear();
        worker.shutdownNow();
    }
}
