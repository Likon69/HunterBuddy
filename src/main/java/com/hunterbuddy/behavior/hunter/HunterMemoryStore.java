package com.hunterbuddy.behavior.hunter;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class HunterMemoryStore implements AutoCloseable {
    private final Gson gson = new Gson();
    private final Path path;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-memory");
        thread.setDaemon(true);
        return thread;
    });

    public HunterMemoryStore(Path path) { this.path = path; }

    public CompletableFuture<HunterMemory> load() {
        return CompletableFuture.supplyAsync(() -> {
            if (!Files.exists(path)) return new HunterMemory();
            try {
                int version = version();
                if (version == 1) return new HunterLegacyMemory(this, gson).load(path);
                if (version != 2) throw new IOException("Unsupported hunter memory version");
                try (var reader = Files.newBufferedReader(path)) { return gson.fromJson(reader, HunterMemory.class); }
            } catch (IOException | RuntimeException ex) {
                throw new IllegalStateException("Cannot load hunter memory " + path, ex);
            }
        }, worker);
    }

    public CompletableFuture<HunterRegionSnapshot> load(String server, HunterDimension dimension, long key) {
        return CompletableFuture.supplyAsync(() -> read(regionPath(server, dimension, key)), worker);
    }

    public CompletableFuture<Void> save(String server, HunterDimension dimension, long key, HunterRegionSnapshot snapshot) {
        return CompletableFuture.runAsync(() -> write(regionPath(server, dimension, key), snapshot), worker);
    }

    public CompletableFuture<Void> save(HunterMemory snapshot) {
        return CompletableFuture.runAsync(() -> write(path, snapshot), worker);
    }

    public CompletableFuture<Void> complete(String server, HunterDimension dimension, HunterSegment segment) {
        return CompletableFuture.runAsync(() -> {
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            Set<Long> owners = new java.util.HashSet<>();
            for (long cell : java.util.List.of(segment.centerline().getFirst(), anchor, segment.centerline().getLast())) {
                owners.add(HunterRegion.key(HunterCell.x(cell), HunterCell.z(cell)));
            }
            for (long key : owners) {
                Path file = regionPath(server, dimension, key);
                HunterRegionSnapshot snapshot = read(file);
                if (snapshot == null) continue;
                Set<String> traversed = new java.util.HashSet<>(snapshot.traversed());
                if (key == HunterRegion.key(HunterCell.x(anchor), HunterCell.z(anchor))) traversed.add(segment.id());
                write(file, new HunterRegionSnapshot(snapshot.x(), snapshot.z(), snapshot.frontier().stream()
                    .filter(branch -> !branch.segment().equals(segment.id())).toList(), snapshot.nodes(), snapshot.segments(), traversed,
                    snapshot.portals(), snapshot.states(), snapshot.firstSeen(), snapshot.lastSeen(), snapshot.arrivalMs(), snapshot.widths()));
            }
        }, worker);
    }

    public CompletableFuture<HunterFrontier> frontier(String server, HunterDimension dimension, double x, double z, Set<String> excluded) {
        return CompletableFuture.supplyAsync(() -> {
            Path directory = directory(server, dimension);
            if (!Files.isDirectory(directory)) return null;
            HunterFrontier best = null;
            double value = -1;
            try (var paths = Files.list(directory)) {
                var iterator = paths.filter(file -> file.getFileName().toString().endsWith(".json")).iterator();
                while (iterator.hasNext()) {
                    try (var reader = new com.google.gson.stream.JsonReader(Files.newBufferedReader(iterator.next()))) {
                        reader.beginObject();
                        while (reader.hasNext()) {
                            if (!reader.nextName().equals("frontier")) { reader.skipValue(); continue; }
                            reader.beginArray();
                            while (reader.hasNext()) {
                                HunterFrontier branch = gson.fromJson(reader, HunterFrontier.class);
                                double merit = branch.priority() / (1 + Math.hypot(HunterCell.x(branch.target()) * 16.0 + 8 - x,
                                    HunterCell.z(branch.target()) * 16.0 + 8 - z));
                                if (!excluded.contains(branch.id()) && merit > value) { best = branch; value = merit; }
                            }
                            break;
                        }
                    }
                }
            } catch (IOException ex) { throw new IllegalStateException("Cannot inspect saved hunter frontier", ex); }
            return best;
        }, worker);
    }

    HunterRegionSnapshot read(Path file) {
        if (!Files.exists(file)) return null;
        try (var reader = Files.newBufferedReader(file)) {
            HunterRegionSnapshot snapshot = gson.fromJson(reader, HunterRegionSnapshot.class);
            snapshot.region();
            if (snapshot.nodes() == null || snapshot.segments() == null || snapshot.frontier() == null
                || snapshot.traversed() == null || snapshot.portals() == null) throw new IOException("Missing regional metadata");
            return snapshot;
        } catch (IOException | RuntimeException ex) { throw new IllegalStateException("Cannot read hunter region " + file, ex); }
    }

    Path directory(String server, HunterDimension dimension) {
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(server.getBytes(StandardCharsets.UTF_8)));
            return path.resolveSibling("hunter-regions").resolve(hash).resolve(dimension.name());
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    Path regionPath(String server, HunterDimension dimension, long key) {
        return directory(server, dimension).resolve(HunterCell.x(key) + "_" + HunterCell.z(key) + ".json");
    }

    void write(Path file, Object snapshot) {
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp-" + java.util.UUID.randomUUID());
            try (var writer = Files.newBufferedWriter(temporary)) { gson.toJson(snapshot, writer); }
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException ex) { throw new IllegalStateException("Cannot save hunter memory " + file, ex); }
    }

    private int version() throws IOException {
        try (var reader = new com.google.gson.stream.JsonReader(Files.newBufferedReader(path))) {
            reader.beginObject();
            while (reader.hasNext()) {
                if (reader.nextName().equals("version")) return reader.nextInt();
                reader.skipValue();
            }
        }
        throw new IOException("Missing hunter memory version");
    }
    @Override
    public void close() { worker.shutdown(); }
}
