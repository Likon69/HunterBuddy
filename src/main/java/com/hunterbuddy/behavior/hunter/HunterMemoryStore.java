package com.hunterbuddy.behavior.hunter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class HunterMemoryStore implements AutoCloseable {
    private final Gson gson = new GsonBuilder().create();
    private final Path path;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-memory");
        thread.setDaemon(true);
        return thread;
    });
    private CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);

    public HunterMemoryStore(Path path) {
        this.path = path;
    }

    public HunterMemory load() {
        if (!Files.exists(path)) return new HunterMemory();
        try {
            JsonObject document = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!document.has("version") || !document.has("servers")) throw new IOException("Missing hunter memory schema");
            HunterMemory memory = gson.fromJson(document, HunterMemory.class);
            if (memory == null || memory.version != 1 || memory.servers == null) throw new IOException("Unsupported hunter memory schema");
            for (var dimensions : memory.servers.values()) {
                if (dimensions == null) throw new IOException("Missing dimension memory");
                for (HunterGrid grid : dimensions.values()) {
                    if (grid == null || grid.cells == null || grid.nodes == null || grid.segments == null || grid.traversed == null
                        || grid.frontier == null || grid.portals == null || grid.widthSamples == null || grid.playerTrace == null) {
                        throw new IOException("Incomplete dimension memory");
                    }
                }
            }
            return memory;
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Cannot read hunter memory: " + path, ex);
        }
    }

    public void save(HunterMemory memory, boolean force) {
        if (pending.isCompletedExceptionally()) pending.join();
        if (!force && !pending.isDone()) return;
        String snapshot = gson.toJson(memory);
        pending = pending.thenRunAsync(() -> write(snapshot), writer);
    }

    private void write(String snapshot) {
        try {
            Files.createDirectories(path.getParent());
            Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temporary, snapshot, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot save hunter memory: " + path, ex);
        }
    }

    @Override
    public void close() {
        try {
            pending.join();
        } finally {
            writer.shutdown();
        }
    }
}
