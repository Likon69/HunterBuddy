package com.hunterbuddy.behavior.hunter.memory.regions;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.session.HunterPilotState;
import com.hunterbuddy.behavior.hunter.perception.chunks.PaletteState;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionBits;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionBranches;
import com.hunterbuddy.behavior.hunter.search.HunterGroupCandidates;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.MeteorClient;

public final class HunterMemoryStore {
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), task -> {
        Thread thread = new Thread(task, "hunter-memory");
        thread.setDaemon(true);
        return thread;
    });
    private final Gson gson = new Gson();

    private final Path path;
    private final Consumer<String> log;

    public HunterMemoryStore(Path path, Consumer<String> log) { this.path = path; this.log = log; }

    public static HunterMemoryStore open(Consumer<String> log) {
        return new HunterMemoryStore(MeteorClient.FOLDER.toPath().resolve("hunterbuddy/hunter-memory.json"), log);
    }

    public CompletableFuture<HunterMemory> load() {
        return CompletableFuture.supplyAsync(() -> {
            if (!Files.exists(path)) return new HunterMemory();
            try {
                int version = version();
                if (version != 2) throw new IOException("Unsupported hunter memory version " + version + "; expected 2; original file preserved");
                try (var reader = Files.newBufferedReader(path)) { return gson.fromJson(reader, HunterMemory.class); }
            } catch (IOException | RuntimeException ex) {
                throw new IllegalStateException("Cannot load hunter memory " + path, ex);
            }
        }, WORKER);
    }

    public CompletableFuture<HunterRegionSnapshot> load(String server, HunterDimension dimension, long key) {
        return CompletableFuture.supplyAsync(() -> read(regionPath(server, dimension, key)), WORKER);
    }

    public CompletableFuture<Map<String, HunterTrailMap.Branch>> selectionBranches(String server, HunterDimension dimension, Set<String> ids) {
        HunterSelectionReadProbe probe = new HunterSelectionReadProbe("branches", ids.size(), WORKER.getQueue().size(), WORKER.getActiveCount(), log);
        return CompletableFuture.supplyAsync(() -> probe.measure(Map::size, () -> HunterSelectionBranches.read(directory(server, dimension), ids, gson, log, probe.fileRead())), WORKER);
    }

    public CompletableFuture<Map<String, List<HunterLineBit>>> selectionBits(String server, HunterDimension dimension, Set<String> ids) {
        HunterSelectionReadProbe probe = new HunterSelectionReadProbe("bits", ids.size(), WORKER.getQueue().size(), WORKER.getActiveCount(), log);
        return CompletableFuture.supplyAsync(() -> probe.measure(Map::size, () -> HunterSelectionBits.read(directory(server, dimension), ids, gson, log, probe.fileRead())), WORKER);
    }

    public CompletableFuture<Void> save(String server, HunterDimension dimension, long key, HunterRegionSnapshot snapshot) {
        return CompletableFuture.runAsync(() -> write(regionPath(server, dimension, key), snapshot), WORKER);
    }

    public CompletableFuture<Void> save(HunterMemory snapshot) {
        return CompletableFuture.runAsync(() -> write(path, snapshot), WORKER);
    }

    public CompletableFuture<HunterPilotState> loadPilotState(String server) {
        return CompletableFuture.supplyAsync(() -> readPilotState(directory(server).resolve("pilot-state.json")), WORKER);
    }

    public CompletableFuture<Void> savePilotState(String server, HunterPilotState snapshot) {
        return CompletableFuture.runAsync(() -> write(directory(server).resolve("pilot-state.json"), snapshot), WORKER);
    }

    public CompletableFuture<HunterGridBits> loadBits(String server, HunterDimension dimension) {
        return CompletableFuture.supplyAsync(() -> readBits(bitsPath(server, dimension)), WORKER);
    }

    public CompletableFuture<Void> saveBits(String server, HunterDimension dimension, HunterGridBits bits) {
        return CompletableFuture.runAsync(() -> write(bitsPath(server, dimension), bits), WORKER);
    }

    public CompletableFuture<Integer> clearRoutes(String server) {
        return CompletableFuture.supplyAsync(() -> {
            int cleared = 0;
            for (HunterDimension dimension : HunterDimension.values()) {
                clearFlown(server, dimension);
                Path directory = directory(server, dimension);
                if (!Files.isDirectory(directory)) continue;
                try (var files = Files.list(directory)) {
                    var regions = files.filter(file -> Files.isRegularFile(file) && file.getFileName().toString().endsWith(".json")).iterator();
                    while (regions.hasNext()) if (clearRoute(regions.next())) cleared++;
                } catch (IOException ex) { throw new IllegalStateException("Cannot clear saved hunter route state in " + directory, ex); }
            }
            return cleared;
        }, WORKER);
    }

    private boolean clearRoute(Path file) {
        JsonObject snapshot;
        try (var reader = Files.newBufferedReader(file)) {
            snapshot = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException ex) { throw new IllegalStateException("Cannot clear saved hunter route state in " + file, ex); }
        JsonArray states = snapshot.getAsJsonArray("states");
        if (states == null || states.size() != 1024) throw new IllegalStateException("Invalid hunter region states in " + file);
        boolean changed = false;
        int mask = HunterCell.VISITED << 8;
        for (int index = 0; index < states.size(); index++) {
            int state = states.get(index).getAsInt();
            if ((state & mask) == 0) continue;
            states.set(index, new JsonPrimitive((short) (state & ~mask)));
            changed = true;
        }
        changed |= emptied(snapshot, "frontier");
        changed |= emptied(snapshot, "traversed");
        changed |= snapshot.remove("trailMap") != null;
        if (changed) write(file, snapshot);
        return changed;
    }

    private static boolean emptied(JsonObject snapshot, String name) {
        JsonArray values = snapshot.getAsJsonArray(name);
        if (values == null || values.isEmpty()) return false;
        snapshot.add(name, new JsonArray());
        return true;
    }

    public CompletableFuture<int[]> forgetExplored(String server, HunterDimension dimension, HunterGridBits.Rect zone) {
        return CompletableFuture.supplyAsync(() -> {
            Path file = bitsPath(server, dimension);
            HunterGridBits bits = readBits(file).withoutExplored(zone);
            if (bits.forgotten().size() >= HunterGridBits.MAX_ZONES) log.accept("HunterBot FORGOTTEN_ZONE_DROPPED limit=" + HunterGridBits.MAX_ZONES);
            write(file, bits.withZone(zone));
            int regions = 0, cells = 0;
            for (int rx = Math.floorDiv(zone.minX(), HunterRegion.CHUNKS); rx <= Math.floorDiv(zone.maxX(), HunterRegion.CHUNKS); rx++) {
                for (int rz = Math.floorDiv(zone.minZ(), HunterRegion.CHUNKS); rz <= Math.floorDiv(zone.maxZ(), HunterRegion.CHUNKS); rz++) {
                    Path region = regionPath(server, dimension, HunterCell.key(rx, rz));
                    int cleared = Files.exists(region) ? clearVisited(region, rx, rz, zone) : 0;
                    if (cleared > 0) regions++;
                    cells += cleared;
                }
            }
            return new int[] {regions, cells};
        }, WORKER);
    }

    private int clearVisited(Path file, int rx, int rz, HunterGridBits.Rect zone) {
        JsonObject snapshot;
        try (var reader = Files.newBufferedReader(file)) {
            snapshot = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException ex) { throw new IllegalStateException("Cannot forget explored cells in " + file, ex); }
        JsonArray states = snapshot.getAsJsonArray("states");
        if (states == null || states.size() != 1024) throw new IllegalStateException("Invalid hunter region states in " + file);
        int cleared = 0;
        int mask = HunterCell.VISITED << 8;
        for (int index = 0; index < states.size(); index++) {
            int state = states.get(index).getAsInt();
            if ((state & mask) == 0 || !zone.contains(rx * HunterRegion.CHUNKS + index % HunterRegion.CHUNKS, rz * HunterRegion.CHUNKS + index / HunterRegion.CHUNKS)) continue;
            states.set(index, new JsonPrimitive((short) (state & ~mask)));
            cleared++;
        }
        if (cleared > 0) write(file, snapshot);
        return cleared;
    }

    private void clearFlown(String server, HunterDimension dimension) {
        Path file = bitsPath(server, dimension);
        if (Files.exists(file)) write(file, readBits(file).withoutFlown());
    }

    private HunterGridBits readBits(Path file) {
        try {
            if (!Files.exists(file)) return HunterGridBits.EMPTY;
            try (var reader = Files.newBufferedReader(file)) {
                HunterGridBits bits = gson.fromJson(reader, HunterGridBits.class);
                if (bits == null) throw new IOException("Missing hunter grid bits");
                return bits;
            }
        } catch (IOException | RuntimeException ex) {
            String reason = ex.getMessage();
            try { quarantine(file, ex); }
            catch (RuntimeException preserve) { reason += "; " + preserve.getMessage(); }
            log.accept("HunterBot BITS_UNREADABLE reason=" + reason);
            return HunterGridBits.EMPTY;
        }
    }

    private HunterPilotState readPilotState(Path file) {
        try {
            if (!Files.exists(file)) return new HunterPilotState();
            try (var reader = Files.newBufferedReader(file)) {
                HunterPilotState snapshot = gson.fromJson(reader, HunterPilotState.class);
                if (snapshot == null) throw new IOException("Missing hunter pilot state");
                return snapshot;
            }
        } catch (IOException | RuntimeException ex) {
            String reason = ex.getMessage();
            try { quarantine(file, ex); }
            catch (RuntimeException preserve) { reason += "; " + preserve.getMessage(); }
            log.accept("HunterBot PILOT_STATE_UNREADABLE reason=" + reason);
            return new HunterPilotState();
        }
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
                    snapshot.portals(), snapshot.states(), snapshot.firstSeen(), snapshot.lastSeen(), snapshot.arrivalMs(), snapshot.widths(),
                    snapshot.signals(), snapshot.signalKinds(), snapshot.checks(), snapshot.trailMap()));
            }
        }, WORKER);
    }

    public CompletableFuture<HunterFrontier> frontier(String server, HunterDimension dimension, double x, double z, Set<String> excluded) {
        return CompletableFuture.supplyAsync(() -> {
            Path directory = directory(server, dimension);
            if (!Files.isDirectory(directory)) return null;
            FrontierSearch search = new FrontierSearch(x, z, excluded);
            try (var paths = Files.list(directory)) {
                var iterator = paths.filter(file -> file.getFileName().toString().endsWith(".json")).iterator();
                while (iterator.hasNext()) {
                    Path file = iterator.next();
                    inspectFrontier(file, search);
                }
            } catch (IOException ex) { throw new IllegalStateException("Cannot inspect saved hunter frontier", ex); }
            return search.best;
        }, WORKER);
    }

    private void inspectFrontier(Path file, FrontierSearch search) {
        try (var reader = new com.google.gson.stream.JsonReader(Files.newBufferedReader(file))) {
            reader.beginObject();
            while (reader.hasNext()) {
                if (!reader.nextName().equals("frontier")) { reader.skipValue(); continue; }
                readFrontierCandidates(reader, search);
                break;
            }
        } catch (IOException | RuntimeException ex) { quarantine(file, ex); }
    }

    private void readFrontierCandidates(com.google.gson.stream.JsonReader reader, FrontierSearch search) throws IOException {
        reader.beginArray();
        while (reader.hasNext()) {
            HunterFrontier branch = gson.fromJson(reader, HunterFrontier.class);
            search.consider(branch);
        }
    }

    private static final class FrontierSearch {
        private final double x;
        private final double z;
        private final Set<String> excluded;
        private HunterFrontier best;
        private double value = -1;

        private FrontierSearch(double x, double z, Set<String> excluded) {
            this.x = x;
            this.z = z;
            this.excluded = excluded;
        }

        private void consider(HunterFrontier branch) {
            double merit = branch.priority() / (1 + Math.hypot(HunterCell.x(branch.target()) * 16.0 + 8 - x,
                HunterCell.z(branch.target()) * 16.0 + 8 - z));
            if (!excluded.contains(branch.id()) && merit > value) { best = branch; value = merit; }
        }
    }



    public CompletableFuture<HunterGroupCandidates> savedGroupCandidates(String server, HunterDimension dimension) {
        return CompletableFuture.supplyAsync(() -> savedSegments(server, dimension), WORKER);
    }

    private HunterGroupCandidates savedSegments(String server, HunterDimension dimension) {
        Path directory = directory(server, dimension);
        if (!Files.isDirectory(directory)) return HunterGroupCandidates.EMPTY;
        java.util.List<HunterSegment> segments = new java.util.ArrayList<>();
        Set<String> traversed = new java.util.HashSet<>();
        Set<String> hubs = new java.util.HashSet<>();
        try (var paths = Files.list(directory)) {
            var iterator = paths.filter(file -> file.getFileName().toString().endsWith(".json")).iterator();
            while (iterator.hasNext()) readSegments(iterator.next(), segments, traversed, hubs);
        } catch (IOException ex) { throw new IllegalStateException("Cannot inspect saved hunter segments", ex); }
        return new HunterGroupCandidates(segments, traversed, hubs, null, null);
    }

    private void readSegments(Path file, java.util.List<HunterSegment> segments, Set<String> traversed, Set<String> hubs) {
        try (var reader = new com.google.gson.stream.JsonReader(Files.newBufferedReader(file))) {
            reader.beginObject();
            while (reader.hasNext()) {
                switch (reader.nextName()) {
                    case "segments" -> { reader.beginArray(); while (reader.hasNext()) segments.add(gson.fromJson(reader, HunterSegment.class)); reader.endArray(); }
                    case "traversed" -> { reader.beginArray(); while (reader.hasNext()) traversed.add(reader.nextString()); reader.endArray(); }
                    case "nodes" -> { reader.beginArray(); while (reader.hasNext()) noteHub(JsonParser.parseReader(reader).getAsJsonObject(), hubs); reader.endArray(); }
                    default -> reader.skipValue();
                }
            }
        } catch (IOException | RuntimeException ex) { quarantine(file, ex); }
    }

    private void noteHub(JsonObject node, Set<String> hubs) {
        if (!HunterNode.Kind.HUB.name().equals(node.get("kind").getAsString())) return;
        node.getAsJsonArray("segments").forEach(id -> hubs.add(id.getAsString()));
    }

    HunterRegionSnapshot read(Path file) {
        if (!Files.exists(file)) return null;
        try (var reader = Files.newBufferedReader(file)) {
            HunterRegionSnapshot snapshot = gson.fromJson(reader, HunterRegionSnapshot.class);
            snapshot.region();
            if (snapshot.nodes() == null || snapshot.segments() == null || snapshot.frontier() == null
                || snapshot.traversed() == null || snapshot.portals() == null) throw new IOException("Missing regional metadata");
            if (!file.getFileName().toString().equals(snapshot.x() + "_" + snapshot.z() + ".json")) throw new IOException("Region coordinate mismatch");
            for (short state : snapshot.states()) {
                if ((state & 7) > ChunkEra.values().length || (state >> 3 & 7) >= PaletteState.values().length) {
                    throw new IOException("Invalid packed cell state");
                }
            }
            for (HunterSignal signal : snapshot.signals()) {
                if (signal.kind() == null || signal.era() == null || HunterRegion.key(signal.chunkX(), signal.chunkZ())
                    != HunterCell.key(snapshot.x(), snapshot.z())) throw new IOException("Invalid regional signal");
            }
            validateMetadata(snapshot, file);
            for (HunterCheckRecord check : snapshot.checks()) {
                if (check == null || check.id() == null || check.nether() == null || check.result() == null
                    || HunterRegion.key((int) Math.floor(check.nether().x() / 16), (int) Math.floor(check.nether().z() / 16))
                    != HunterCell.key(snapshot.x(), snapshot.z())) throw new IOException("Invalid regional portal check");
            }
            return snapshot;
        } catch (IOException | RuntimeException ex) {
            quarantine(file, ex);
            return null;
        }
    }

    private void validateMetadata(HunterRegionSnapshot snapshot, Path file) throws IOException {
        long owner = HunterCell.key(snapshot.x(), snapshot.z());
        for (HunterNode node : snapshot.nodes()) {
            if (node == null || node.id() == null || node.dimension() == null || node.kind() == null || node.square() == null
                || node.era() == null || node.segments() == null || node.reasons() == null || node.decision() == null || node.announced() == null
                || node.reasons().stream().anyMatch(java.util.Objects::isNull) || node.segments().stream().anyMatch(java.util.Objects::isNull)
                || node.slack() < 0 || HunterRegion.key(node.chunkX(), node.chunkZ()) != owner
                || !node.dimension().name().equals(file.getParent().getFileName().toString())) throw new IOException("Invalid regional node");
            if (node.shadow() != null && (node.shadow().dimension() == null || node.shadow().linkedNode() == null
                || node.shadow().window() != null && !node.shadow().window().valid())) throw new IOException("Invalid node shadow");
        }
        for (HunterSegment segment : snapshot.segments()) {
            if (segment == null || segment.id() == null || segment.era() == null || segment.centerline().isEmpty()) throw new IOException("Invalid regional segment");
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            if (HunterRegion.key(HunterCell.x(anchor), HunterCell.z(anchor)) != owner) throw new IOException("Invalid segment owner");
        }
        for (HunterFrontier branch : snapshot.frontier()) {
            if (branch == null || branch.id() == null || branch.node() == null || branch.segment() == null
                || HunterRegion.key(HunterCell.x(branch.target()), HunterCell.z(branch.target())) != owner) throw new IOException("Invalid regional frontier");
        }
        for (HunterPortal portal : snapshot.portals()) {
            if (portal == null || portal.id() == null || portal.source() == null
                || portal.origin() != null && !portal.origin().valid()
                || HunterRegion.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16)) != owner) throw new IOException("Invalid regional portal");
        }
    }

    private void quarantine(Path file, Exception cause) {
        Path backup = file.resolveSibling(file.getFileName() + ".corrupt-" + System.currentTimeMillis() + "-" + java.util.UUID.randomUUID());
        try {
            Files.move(file, backup);
            log.accept("HunterBot REGION_QUARANTINED file=" + file + " backup=" + backup + " reason=" + cause.getMessage());
        } catch (IOException move) {
            throw new IllegalStateException("Cannot preserve unreadable hunter region " + file, move);
        }
    }

    private Path directory(String server, HunterDimension dimension) {
        return directory(server).resolve(dimension.name());
    }

    private Path directory(String server) {
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(server.getBytes(StandardCharsets.UTF_8)));
            return path.resolveSibling("hunter-regions").resolve(hash);
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    private Path bitsPath(String server, HunterDimension dimension) { return directory(server).resolve("bits-" + dimension.name() + ".json"); }

    public Path atlasPath(String server, HunterDimension dimension) { return directory(server).resolve("atlas-" + dimension.name() + ".hatlas"); }

    private Path regionPath(String server, HunterDimension dimension, long key) {
        return directory(server, dimension).resolve(HunterCell.x(key) + "_" + HunterCell.z(key) + ".json");
    }

    private void write(Path file, Object snapshot) {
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
}
