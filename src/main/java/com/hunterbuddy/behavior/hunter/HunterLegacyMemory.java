package com.hunterbuddy.behavior.hunter;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HunterLegacyMemory {
    private final HunterMemoryStore store;
    private final Gson gson;

    public HunterLegacyMemory(HunterMemoryStore store, Gson gson) { this.store = store; this.gson = gson; }

    public HunterMemory load(Path path) throws IOException {
        Files.copy(path, path.resolveSibling(path.getFileName() + ".v1-backup"), StandardCopyOption.REPLACE_EXISTING);
        HunterMemory memory = new HunterMemory();
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(path))) {
            reader.beginObject();
            while (reader.hasNext()) {
                if (!reader.nextName().equals("servers")) { reader.skipValue(); continue; }
                reader.beginObject();
                while (reader.hasNext()) {
                    String server = reader.nextName();
                    reader.beginObject();
                    while (reader.hasNext()) {
                        HunterDimension dimension = HunterDimension.valueOf(reader.nextName());
                        HunterGrid grid = memory.server(server).get(dimension);
                        migrateDimension(reader, server, dimension, grid);
                    }
                    reader.endObject();
                }
                reader.endObject();
            }
            reader.endObject();
        }
        HunterMemory compact = memory.snapshot();
        store.write(path, compact);
        return compact;
    }

    private void migrateDimension(JsonReader reader, String server, HunterDimension dimension, HunterGrid grid) throws IOException {
        Path directory = store.directory(server, dimension);
        Files.createDirectories(directory);
        Path traversed = directory.resolve("migration-traversed.txt");
        try (BufferedWriter ids = Files.newBufferedWriter(traversed)) {
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                if (field.equals("measuredVd")) { grid.measuredVd = reader.nextInt(); continue; }
                if (field.equals("traversed")) {
                    reader.beginArray();
                    while (reader.hasNext()) { ids.write(reader.nextString()); ids.newLine(); }
                    reader.endArray();
                } else if (field.equals("playerTrace")) {
                    reader.beginArray();
                    while (reader.hasNext()) {
                        long key = reader.nextLong();
                        ensure(server, dimension, grid, HunterCell.x(key), HunterCell.z(key));
                        grid.visit(key);
                    }
                    reader.endArray();
                } else if (Set.of("cells", "nodes", "segments", "frontier", "portals", "widthSamples").contains(field)) {
                    reader.beginObject();
                    while (reader.hasNext()) migrateEntry(reader, reader.nextName(), field, server, dimension, grid);
                    reader.endObject();
                } else reader.skipValue();
            }
            reader.endObject();
        }
        for (long key : List.copyOf(grid.regions.keySet())) flush(server, dimension, grid, key);
        try (var files = Files.list(directory)) {
            var iterator = files.filter(file -> file.getFileName().toString().endsWith(".json")).iterator();
            while (iterator.hasNext()) {
                Path file = iterator.next();
                HunterRegionSnapshot snapshot = store.read(file);
                Set<String> segmentIds = new HashSet<>();
                snapshot.segments().forEach(segment -> segmentIds.add(segment.id()));
                Set<String> visited = new HashSet<>(snapshot.traversed());
                try (var lines = Files.lines(traversed)) { lines.filter(segmentIds::contains).forEach(visited::add); }
                store.write(file, new HunterRegionSnapshot(snapshot.x(), snapshot.z(), snapshot.frontier(), snapshot.nodes(),
                    snapshot.segments(), visited, snapshot.portals(), snapshot.states(), snapshot.firstSeen(), snapshot.lastSeen(),
                    snapshot.arrivalMs(), snapshot.widths()));
            }
        }
        Files.deleteIfExists(traversed);
    }

    private void migrateEntry(JsonReader reader, String id, String field, String server, HunterDimension dimension, HunterGrid grid) throws IOException {
        if (field.equals("cells")) {
            JsonObject cell = gson.fromJson(reader, JsonObject.class);
            ChunkEra era;
            try { era = ChunkEra.valueOf(cell.get("era").getAsString()); }
            catch (IllegalArgumentException ex) { era = ChunkEra.MODERN_UNCERTAIN; }
            if (era == ChunkEra.UNSEEN) era = ChunkEra.MODERN_UNCERTAIN;
            int x = cell.get("x").getAsInt();
            int z = cell.get("z").getAsInt();
            ensure(server, dimension, grid, x, z);
            grid.put(new HunterCell(x, z, era, cell.get("firstSeenAt").getAsLong(), cell.get("seenAt").getAsLong(),
                PaletteState.valueOf(cell.get("palette").getAsString()), cell.get("arrivalMs").getAsInt(),
                HunterCell.Arrival.valueOf(cell.get("arrival").getAsString()), 0));
        } else if (field.equals("nodes")) {
            HunterNode node = gson.fromJson(reader, HunterNode.class);
            if (node.square == null || node.era == null) return;
            ensure(server, dimension, grid, node.chunkX, node.chunkZ);
            grid.putNode(node);
        } else if (field.equals("segments")) {
            HunterSegment segment = gson.fromJson(reader, HunterSegment.class);
            if (segment.era() == null || segment.centerline().isEmpty()) return;
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            ensure(server, dimension, grid, HunterCell.x(anchor), HunterCell.z(anchor));
            grid.putSegment(segment);
        } else if (field.equals("frontier")) {
            HunterFrontier branch = gson.fromJson(reader, HunterFrontier.class);
            ensure(server, dimension, grid, HunterCell.x(branch.target()), HunterCell.z(branch.target()));
            grid.putFrontier(branch);
        } else if (field.equals("portals")) {
            HunterPortal portal = gson.fromJson(reader, HunterPortal.class);
            ensure(server, dimension, grid, (int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16));
            grid.putPortal(portal);
        } else {
            long key = Long.parseLong(id);
            int width = reader.nextInt();
            ensure(server, dimension, grid, HunterCell.x(key), HunterCell.z(key));
            grid.region(HunterCell.x(key), HunterCell.z(key)).width(HunterCell.x(key), HunterCell.z(key), width);
        }
    }

    private void ensure(String server, HunterDimension dimension, HunterGrid grid, int x, int z) {
        long key = HunterRegion.key(x, z);
        if (grid.regions.containsKey(key)) return;
        if (grid.regions.size() >= 16) flush(server, dimension, grid, grid.regions.keySet().iterator().next());
        HunterRegionSnapshot snapshot = store.read(store.regionPath(server, dimension, key));
        if (snapshot == null) grid.region(x, z);
        else grid.install(snapshot);
    }

    private void flush(String server, HunterDimension dimension, HunterGrid grid, long key) {
        store.write(store.regionPath(server, dimension, key), grid.snapshot(key));
        grid.evict(key);
    }
}
