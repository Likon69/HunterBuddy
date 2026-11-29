package com.hunterbuddy.behavior.hunter.journal.trace;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import meteordevelopment.meteorclient.MeteorClient;

public final class HunterTraceFiles {
    public static final long FILE_BYTES = 4L * 1024 * 1024;
    public static final int FILES = 5;
    private static final int QUEUE = 4096;
    private static final String PREFIX = "hunter-trace-";
    private static final String SUFFIX = ".log";
    private static HunterTraceFiles shared;

    private final Path directory;
    private final long fileBytes;
    private final int files;
    private final BlockingQueue<String> queue;
    private final AtomicLong dropped = new AtomicLong();
    private long reportedDropped;
    private volatile boolean running = true;
    private final Thread writer;
    private BufferedWriter out;
    private long written;
    private int index;

    public HunterTraceFiles(Path directory, long fileBytes, int files, int queueCapacity) {
        this.directory = directory;
        this.fileBytes = fileBytes;
        this.files = files;
        queue = new ArrayBlockingQueue<>(queueCapacity);
        writer = new Thread(this::run, "hunter-trace-files");
        writer.setDaemon(true);
        writer.start();
    }

    public static synchronized HunterTraceFiles shared() {
        if (shared == null) shared = new HunterTraceFiles(MeteorClient.FOLDER.toPath().resolve("hunterbuddy/trace"), FILE_BYTES, FILES, QUEUE);
        return shared;
    }

    public boolean offer(String line) {
        if (queue.offer(line)) return true;
        dropped.incrementAndGet();
        return false;
    }

    public long dropped() { return dropped.get(); }

    public boolean idle() { return queue.isEmpty(); }

    public void close() {
        running = false;
        writer.interrupt();
        try { writer.join(2000); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }

    private void run() {
        try {
            Files.createDirectories(directory);
            index = nextIndex();
            while (running || !queue.isEmpty()) {
                String line = queue.poll(200, TimeUnit.MILLISECONDS);
                if (line != null) write(line);
                else flush();
                reportDrops();
            }
        } catch (InterruptedException ex) {
            drain();
        } catch (IOException | RuntimeException ex) {
            running = false;
        } finally {
            closeFile();
        }
    }

    private void drain() {
        try {
            for (String line = queue.poll(); line != null; line = queue.poll()) write(line);
        } catch (IOException ex) {
            running = false;
        }
    }

    private void reportDrops() throws IOException {
        long now = dropped.get();
        if (now == reportedDropped) return;
        write("TRACE_DROPPED count=" + (now - reportedDropped));
        reportedDropped = now;
    }

    private void write(String line) throws IOException {
        if (out == null || written >= fileBytes) rotate();
        out.write(line);
        out.write('\n');
        written += line.getBytes(StandardCharsets.UTF_8).length + 1;
    }

    private void flush() {
        try { if (out != null) out.flush(); }
        catch (IOException ex) { running = false; }
    }

    private void rotate() throws IOException {
        closeFile();
        out = Files.newBufferedWriter(directory.resolve(PREFIX + (++index) + SUFFIX), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        written = 0;
        prune();
    }

    private void closeFile() {
        try { if (out != null) out.close(); }
        catch (IOException ex) { running = false; }
        out = null;
    }

    private int nextIndex() throws IOException {
        int highest = 0;
        for (Path file : traceFiles()) highest = Math.max(highest, numberOf(file));
        return highest;
    }

    private void prune() throws IOException {
        List<Path> existing = traceFiles().stream().sorted(java.util.Comparator.comparingInt(HunterTraceFiles::numberOf)).toList();
        for (int i = 0; i < existing.size() - files; i++) Files.deleteIfExists(existing.get(i));
    }

    private List<Path> traceFiles() throws IOException {
        try (Stream<Path> listed = Files.list(directory)) {
            return listed.filter(path -> path.getFileName().toString().startsWith(PREFIX) && path.getFileName().toString().endsWith(SUFFIX)).toList();
        }
    }

    private static int numberOf(Path file) {
        String name = file.getFileName().toString();
        try { return Integer.parseInt(name.substring(PREFIX.length(), name.length() - SUFFIX.length())); }
        catch (NumberFormatException ex) { return 0; }
    }
}
