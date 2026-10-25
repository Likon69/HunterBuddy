package com.hunterbuddy.behavior.trace;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.HunterPerceptionEvent;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;

public final class PerceptionJsonlSink {
    private static final long MAX_FILE_BYTES = 512L * 1024 * 1024;
    private static final int MARKER_BYTES = 1_024;
    private static final int MAX_BATCHES = 16;
    private static final int MAX_QUEUED_EVENTS = 131_072;
    private static final long MAX_AGE_DAYS = 7;
    private static final String FILE_PREFIX = "hunterbot-perception-";
    private final Path directory;
    private final ArrayBlockingQueue<List<HunterPerceptionEvent>> queue = new ArrayBlockingQueue<>(MAX_BATCHES);
    private final Semaphore capacity = new Semaphore(MAX_QUEUED_EVENTS);
    private final AtomicLong dropped = new AtomicLong();
    private final Gson gson = new GsonBuilder().serializeNulls().create();
    private volatile boolean stopped;
    private BufferedWriter writer;
    private Path file;
    private long fileBytes;

    public PerceptionJsonlSink(Path directory) {
        this.directory = Objects.requireNonNull(directory);
        Thread worker = new Thread(this::write, "HunterBot perception JSONL");
        worker.setDaemon(true);
        worker.start();
    }

    public boolean available() { return !stopped; }

    public void accept(List<HunterPerceptionEvent> events) {
        if (events.isEmpty() || stopped) return;
        int entries = entries(events);
        if (!capacity.tryAcquire(entries)) { dropped.addAndGet(entries); return; }
        if (!queue.offer(events)) {
            capacity.release(entries);
            dropped.addAndGet(entries);
        }
    }

    private void write() {
        cleanupOldFiles();
        try {
            while (!Thread.currentThread().isInterrupted()) {
                List<HunterPerceptionEvent> events = queue.take();
                int entries = entries(events);
                try {
                    if (!stopped) writeBatch(events);
                } catch (IOException | RuntimeException failure) {
                    dropped.addAndGet(entries);
                    closeWriter();
                } finally {
                    capacity.release(entries);
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            closeWriter();
        }
    }

    private void writeBatch(List<HunterPerceptionEvent> events) throws IOException {
        Path next = directory.resolve(FILE_PREFIX + LocalDate.now() + ".jsonl");
        if (writer == null || !next.equals(file)) open(next);
        for (HunterPerceptionEvent envelope : events) {
            for (HunterPerceptionEvent event : envelope) {
                if (stopped) break;
                writeEvent(event);
            }
        }
        if (writer != null) writer.flush();
    }

    private int entries(List<HunterPerceptionEvent> events) {
        int entries = 0;
        for (HunterPerceptionEvent event : events) entries += event.entries();
        return entries;
    }

    private void writeEvent(HunterPerceptionEvent event) throws IOException {
        JsonObject document = gson.toJsonTree(event).getAsJsonObject();
        document.addProperty("traceDropped", dropped.get());
        String line = gson.toJson(document) + "\n";
        int bytes = line.getBytes(StandardCharsets.UTF_8).length;
        if (fileBytes + bytes > MAX_FILE_BYTES - MARKER_BYTES) {
            limit(document);
            return;
        }
        writer.write(line);
        fileBytes += bytes;
    }

    private void open(Path next) throws IOException {
        closeWriter();
        Files.createDirectories(directory);
        writer = Files.newBufferedWriter(next, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        file = next;
        fileBytes = Files.size(next);
    }

    private void limit(JsonObject document) throws IOException {
        document.addProperty("kind", "PERCEPTION_GAP");
        document.addProperty("detail", "Perception file size limit reached; recording stopped; replay is incomplete");
        document.remove("data");
        String marker = gson.toJson(document) + "\n";
        stopped = true;
        if (fileBytes + marker.getBytes(StandardCharsets.UTF_8).length <= MAX_FILE_BYTES) writer.write(marker);
        writer.flush();
        closeWriter();
    }

    private void closeWriter() {
        if (writer == null) return;
        try { writer.close(); } catch (IOException ignored) {}
        writer = null;
    }

    private void cleanupOldFiles() {
        try {
            if (!Files.isDirectory(directory)) return;
            Instant cutoff = Instant.now().minus(MAX_AGE_DAYS, ChronoUnit.DAYS);
            try (var listing = Files.list(directory)) {
                listing.filter(path -> path.getFileName().toString().startsWith(FILE_PREFIX)
                    && path.getFileName().toString().endsWith(".jsonl")).forEach(path -> {
                        try {
                            if (Files.getLastModifiedTime(path).toInstant().isBefore(cutoff)) Files.deleteIfExists(path);
                        } catch (IOException ignored) {}
                    });
            }
        } catch (IOException ignored) {}
    }
}
