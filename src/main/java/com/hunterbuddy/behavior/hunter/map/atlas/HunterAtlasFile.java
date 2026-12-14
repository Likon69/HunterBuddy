package com.hunterbuddy.behavior.hunter.map.atlas;

import com.google.gson.Gson;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class HunterAtlasFile {
    private static final int MAGIC = 0x4841544c;
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 3 * Integer.BYTES;
    private static final int ENTRY_BYTES = 2 * Long.BYTES + Integer.BYTES;
    private static final int MAX_TILE_BYTES = 64 * 1024 * 1024;
    private static final int MAX_TILES = 1000000;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-atlas");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Long, HunterAtlasData.Tile> preload = new HashMap<>();
    private final Gson gson = new Gson();
    private final Path path;
    private volatile Map<Long, Entry> index = Map.of();
    private final CompletableFuture<Void> opening;
    private volatile Map<String, Double> versions = Map.of();
    private volatile Map<Long, Map<String, HunterAtlasData.Line>> savedBranches = Map.of();
    private volatile Map<String, List<Long>> branchTiles = Map.of();

    private record Entry(long offset, int bytes) {}

    HunterAtlasFile(Path path) {
        this.path = path;
        opening = CompletableFuture.runAsync(() -> index = readIndex(), WORKER);
    }

    Set<Long> keys() { return index.keySet(); }
    Map<Long, Map<String, HunterAtlasData.Line>> savedBranches() { return savedBranches; }
    List<Long> branchTiles(String id) { return branchTiles.getOrDefault(id, List.of()); }
    Map<String, Double> versions() { return versions; }
    boolean failed() { return opening.isCompletedExceptionally(); }

    CompletableFuture<HunterAtlasData.Tile> load(long key) {
        return CompletableFuture.supplyAsync(() -> {
            opening.join();
            return tile(key);
        }, WORKER);
    }

    CompletableFuture<Void> save(Map<Long, HunterAtlasData.Tile> changed, Map<Long, Set<String>> removed) {
        return CompletableFuture.runAsync(() -> {
            opening.join();
            Map<Long, HunterAtlasData.Tile> merged = new HashMap<>();
            for (var item : changed.entrySet()) {
                HunterAtlasData.Tile previous = tile(item.getKey());
                Map<String, HunterAtlasData.Line> lines = new HashMap<>(previous.lines());
                Map<String, HunterAtlasData.Mark> marks = new HashMap<>(previous.marks());
                lines.putAll(item.getValue().lines());
                marks.putAll(item.getValue().marks());
                for (String key : removed.getOrDefault(item.getKey(), Set.of())) if (!item.getValue().marks().containsKey(key)) marks.remove(key);
                merged.put(item.getKey(), new HunterAtlasData.Tile(lines, marks));
            }
            write(merged, index.keySet());
        }, WORKER);
    }

    CompletableFuture<Void> clear() {
        return CompletableFuture.runAsync(() -> {
            opening.join();
            write(Map.of(), Set.of());
            preload.clear();
            versions = Map.of();
            branchTiles = Map.of();
            savedBranches = Map.of();
        }, WORKER);
    }

    private HunterAtlasData.Tile tile(long key) {
        HunterAtlasData.Tile cached = preload.remove(key);
        if (cached != null) return cached;
        Entry entry = index.get(key);
        if (entry == null) return HunterAtlasData.Tile.empty();
        try (FileChannel input = FileChannel.open(path, StandardOpenOption.READ)) {
            return known(gson.fromJson(new String(bytes(input, entry), StandardCharsets.UTF_8), HunterAtlasData.Tile.class));
        } catch (IOException ex) { throw new IllegalStateException("Cannot read atlas tile", ex); }
    }

    private static HunterAtlasData.Tile known(HunterAtlasData.Tile tile) {
        return new HunterAtlasData.Tile(tile.lines(), tile.marks().entrySet().stream().filter(mark -> mark.getValue().marker() != null)
            .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    private Map<Long, Entry> readIndex() {
        if (!Files.exists(path)) return Map.of();
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            if (input.readInt() != MAGIC || input.readInt() != VERSION) throw new IOException("Unsupported atlas data");
            int count = input.readInt();
            if (count < 0 || count > MAX_TILES) throw new IOException("Invalid atlas index size");
            Map<Long, Entry> entries = new HashMap<>();
            long size = Files.size(path);
            long first = HEADER_BYTES + (long) count * ENTRY_BYTES;
            for (int i = 0; i < count; i++) {
                long key = input.readLong();
                Entry entry = new Entry(input.readLong(), input.readInt());
                boolean invalidTileRange = entry.offset() < first || entry.bytes() < 0 || entry.bytes() > MAX_TILE_BYTES || entry.offset() + entry.bytes() > size;
                if (invalidTileRange) throw new IOException("Invalid atlas tile range");
                entries.put(key, entry);
            }
            Map<Long, Map<String, HunterAtlasData.Line>> branches = new HashMap<>();
            long offset = first;
            for (var item : entries.entrySet().stream().sorted(java.util.Comparator.comparingLong(e -> e.getValue().offset())).toList()) {
                Entry entry = item.getValue();
                input.skipNBytes(entry.offset() - offset);
                byte[] bytes = input.readNBytes(entry.bytes());
                offset = entry.offset() + entry.bytes();
                try {
                    HunterAtlasData.Tile tile = gson.fromJson(new String(bytes, StandardCharsets.UTF_8), HunterAtlasData.Tile.class);
                    if (tile == null) continue;
                    if (size <= MAX_TILE_BYTES) preload.put(item.getKey(), known(tile));
                    Map<String, HunterAtlasData.Line> lines = new HashMap<>();
                    for (var line : tile.lines().values()) {
                        if (line.kind() == HunterAtlasData.Kind.BRANCH) lines.put(line.id(), line);
                    }
                    if (!lines.isEmpty()) branches.put(item.getKey(), Map.copyOf(lines));
                } catch (com.google.gson.JsonParseException ex) {
                    continue;
                }
            }
            Map<String, List<Long>> keys = new HashMap<>();
            branches.forEach((key, lines) -> lines.keySet().forEach(id -> keys.computeIfAbsent(id, ignored -> new ArrayList<>()).add(key)));
            keys.replaceAll((id, locations) -> List.copyOf(locations));
            versions = HunterAtlasMarks.versions(branches);
            branchTiles = Collections.unmodifiableMap(keys);
            savedBranches = Collections.unmodifiableMap(branches);
            return Map.copyOf(entries);
        } catch (IOException ex) { throw new IllegalStateException("Cannot open atlas; original file preserved", ex); }
    }

    private void write(Map<Long, HunterAtlasData.Tile> changed, Set<Long> retained) {
        Map<Long, byte[]> encoded = new HashMap<>();
        changed.forEach((key, tile) -> encoded.put(key, gson.toJson(tile).getBytes(StandardCharsets.UTF_8)));
        Map<Long, Entry> next = new TreeMap<>();
        for (long key : retained) next.put(key, index.get(key));
        encoded.forEach((key, value) -> next.put(key, new Entry(0, value.length)));
        long offset = HEADER_BYTES + (long) next.size() * ENTRY_BYTES;
        for (long key : next.keySet()) {
            Entry entry = next.get(key);
            next.put(key, new Entry(offset, entry.bytes()));
            offset += entry.bytes();
        }
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            try (FileChannel original = Files.exists(path) ? FileChannel.open(path, StandardOpenOption.READ) : null;
                 FileChannel target = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                DataOutputStream output = new DataOutputStream(Channels.newOutputStream(target));
                output.writeInt(MAGIC);
                output.writeInt(VERSION);
                output.writeInt(next.size());
                for (var entry : next.entrySet()) { output.writeLong(entry.getKey()); output.writeLong(entry.getValue().offset()); output.writeInt(entry.getValue().bytes()); }
                for (long key : next.keySet()) output.write(encoded.containsKey(key) ? encoded.get(key) : bytes(original, index.get(key)));
                output.flush();
                target.force(true);
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            index = Map.copyOf(next);
        } catch (IOException ex) { throw new IllegalStateException("Cannot save atlas; original file preserved", ex); }
    }

    private static byte[] bytes(FileChannel input, Entry entry) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(entry.bytes());
        input.position(entry.offset());
        while (buffer.hasRemaining()) if (input.read(buffer) < 0) throw new IOException("Incomplete atlas tile");
        return buffer.array();
    }
}
