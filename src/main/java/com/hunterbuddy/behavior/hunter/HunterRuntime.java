package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterRuntime implements AutoCloseable {
    private final MinecraftClient client = MinecraftClient.getInstance();
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final Consumer<String> announce;
    private final HunterMemoryStore store;
    private final HunterMemory memory;
    private final HunterChunkClassifier classifier = new HunterChunkClassifier();
    private final HunterArrivalTracker arrivals = new HunterArrivalTracker();
    private final HunterExploration exploration = new HunterExploration();
    private final HunterShadows shadows = new HunterShadows();
    private final HunterScorer scorer = new HunterScorer();
    private final HunterDecision decision = new HunterDecision();
    private final HunterChunkSource source;
    private final HunterHud hud;
    private final HunterWaypoints waypoints;
    private final ExecutorService analyzer = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-topology");
        thread.setDaemon(true);
        return thread;
    });
    private final Deque<Window> windows = new ArrayDeque<>();
    private final Set<Window> queued = new HashSet<>();
    private final Set<String> restored = new HashSet<>();
    private final Map<HunterDimension, Long> lastTrace = new EnumMap<>(HunterDimension.class);
    private Future<HunterTopologyResult> analysis;
    private Window analyzing;
    private String server = "";
    private HunterDimension dimension;
    private int worldId;
    private int connectionId;
    private long observed;
    private long lastAnalysis;
    private long lastSave;
    private long lastDecision;
    private long lastWaypoint;
    private long lastNearbyPlayer;
    private String latest = "OBSERVE: waiting for topology";
    private List<String> latestReasons = List.of();
    private boolean closed;

    public HunterRuntime(HunterSettings settings, Consumer<String> log, Consumer<String> announce) {
        this.settings = settings;
        this.log = log;
        this.announce = announce;
        store = new HunterMemoryStore(MeteorClient.FOLDER.toPath().resolve("hunterbuddy/hunter-memory.json"));
        try {
            memory = store.load();
        } catch (RuntimeException ex) {
            store.close();
            analyzer.shutdownNow();
            throw ex;
        }
        source = new HunterChunkSource(client, this::receive);
        hud = new HunterHud(settings, this::hudLines);
        waypoints = new HunterWaypoints(log);
    }

    public void start() {
        bind();
        MeteorClient.EVENT_BUS.subscribe(source);
        MeteorClient.EVENT_BUS.subscribe(hud);
        log.accept("HunterBot SHADOW: observation only; arrival and decision thresholds are M estimates");
    }

    private boolean bind() {
        if (client.world == null || client.player == null || client.getNetworkHandler() == null) {
            source.clear();
            arrivals.clear();
            lastTrace.clear();
            lastNearbyPlayer = 0;
            dimension = null;
            worldId = 0;
            return false;
        }
        HunterDimension next = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        if (next == null) {
            source.clear();
            dimension = null;
            worldId = 0;
            return false;
        }
        int nextWorld = System.identityHashCode(client.world);
        int nextConnection = System.identityHashCode(client.getNetworkHandler().getConnection());
        if (nextWorld != worldId || nextConnection != connectionId) {
            String nextServer = client.getCurrentServerEntry() != null ? client.getCurrentServerEntry().address
                : client.getServer() == null ? "local" : client.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().toString();
            server = nextServer;
            dimension = next;
            worldId = nextWorld;
            connectionId = nextConnection;
            memory.server(server);
            arrivals.clear();
            lastTrace.clear();
            arrivals.move(client.player.getChunkPos().x, client.player.getChunkPos().z, client.options.getClampedViewDistance(), monotone());
            source.bootstrap();
            if (restored.add(server + ":" + dimension)) {
                for (long key : memory.server(server).get(dimension).cells.keySet()) dirty(HunterCell.x(key), HunterCell.z(key));
            }
        }
        return true;
    }

    private void receive(WorldChunk chunk, boolean received) {
        if (closed || !bind() || client.world == null || chunk.getWorld() != client.world) return;
        HunterGrid grid = memory.server(server).get(dimension);
        long key = HunterCell.key(chunk.getPos().x, chunk.getPos().z);
        if (!received && grid.cells.containsKey(key)) return;
        HunterArrivalTracker.Estimate timing = received ? arrivals.estimate(chunk.getPos().x, chunk.getPos().z,
            monotone(), settings.integer("memory-delay-ms"), settings.integer("generation-delay-ms"))
            : new HunterArrivalTracker.Estimate(-1, HunterCell.Arrival.UNKNOWN, HunterArrivalTracker.Origin.UNKNOWN);
        HunterChunkClassifier.Observation observation = classifier.classify(chunk, dimension, grid.cells.get(key),
            System.currentTimeMillis(), timing, settings.integer("palette-sections"), received);
        grid.cells.put(key, observation.cell());
        if (received) observed++;
        grid.portals.values().removeIf(portal -> portal.source() == HunterPortal.Source.OBSERVED
            && (int) Math.floor(portal.x() / 16) == chunk.getPos().x && (int) Math.floor(portal.z() / 16) == chunk.getPos().z);
        if (observation.activePortal() != null) {
            var pos = observation.activePortal();
            String id = "seen:" + chunk.getPos().x + ":" + chunk.getPos().z;
            grid.portals.put(id, new HunterPortal(id, pos.getX(), pos.getY(), pos.getZ(), HunterPortal.Source.OBSERVED, System.currentTimeMillis()));
        }
        dirty(chunk.getPos().x, chunk.getPos().z);
    }

    private void dirty(int x, int z) {
        Window window = new Window(server, dimension, Math.floorDiv(x, 32) * 32 + 16, Math.floorDiv(z, 32) * 32 + 16);
        if (queued.add(window)) windows.addLast(window);
    }

    public void tick(long tick) {
        if (closed) return;
        boolean available = bind();
        if (available && client.world != null && client.player != null) {
            int x = client.player.getChunkPos().x;
            int z = client.player.getChunkPos().z;
            arrivals.move(x, z, client.options.getClampedViewDistance(), monotone());
            source.poll();
            HunterGrid grid = memory.server(server).get(dimension);
            long key = HunterCell.key(x, z);
            Long previous = lastTrace.put(dimension, key);
            if (previous != null) exploration.trace(grid, previous, key);
            else grid.playerTrace.add(key);
            if (client.world.getPlayers().stream().anyMatch(player -> player != client.player
                && player.squaredDistanceTo(client.player) <= (double) settings.integer("player-radius") * settings.integer("player-radius"))) {
                lastNearbyPlayer = System.currentTimeMillis();
            }
        }
        finishAnalysis();
        if (analysis == null && !windows.isEmpty() && tick - lastAnalysis >= settings.integer("analysis-ticks")) {
            lastAnalysis = tick;
            submitAnalysis();
        }
        if (available && tick - lastDecision >= 20) {
            lastDecision = tick;
            evaluate();
        }
        if (available && tick - lastWaypoint >= 100 && settings.waypoints()) {
            lastWaypoint = tick;
            waypoints.sync(dimension, memory.server(server).get(dimension));
        }
        if (tick - lastSave >= settings.integer("save-ticks")) {
            store.save(memory, false);
            lastSave = tick;
        }
    }

    private void submitAnalysis() {
        analyzing = windows.removeFirst();
        queued.remove(analyzing);
        Window window = analyzing;
        HunterGrid grid = memory.server(window.server()).get(window.dimension());
        HunterTuning tuning = settings.tuning();
        Map<Long, HunterCell> cells = new HashMap<>();
        for (int dx = -tuning.radius(); dx <= tuning.radius(); dx++) for (int dz = -tuning.radius(); dz <= tuning.radius(); dz++) {
            long key = HunterCell.key(window.x() + dx, window.z() + dz);
            HunterCell cell = grid.cells.get(key);
            if (cell != null) cells.put(key, cell);
        }
        int vd = grid.measuredVd;
        long now = System.currentTimeMillis();
        analysis = analyzer.submit(() -> new HunterTopology().analyze(window.dimension(), cells, window.x(), window.z(), vd, tuning, now));
    }

    private void finishAnalysis() {
        if (analysis == null || !analysis.isDone()) return;
        try {
            HunterTopologyResult result = analysis.get();
            HunterGrid grid = memory.server(analyzing.server()).get(result.dimension());
            exploration.merge(grid, result, settings.tuning(), System.currentTimeMillis());
            int previous = grid.measuredVd;
            exploration.measureVd(grid, settings.integer("min-width-samples"));
            if (grid.measuredVd != previous) {
                log.accept("HunterBot MEASURED_VD dimension=" + result.dimension() + " vd=" + grid.measuredVd
                    + " width=" + (2 * grid.measuredVd + 1) + " samples=" + grid.widthSamples.size());
                if (server.equals(analyzing.server()) && dimension == result.dimension()) dirty(result.centerX(), result.centerZ());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Hunter topology interrupted", ex);
        } catch (ExecutionException ex) {
            throw new IllegalStateException("Hunter topology failed", ex.getCause());
        } finally {
            analysis = null;
            analyzing = null;
        }
    }

    private void evaluate() {
        if (client.world == null || client.player == null || dimension == null) return;
        Map<HunterDimension, HunterGrid> grids = memory.server(server);
        shadows.update(grids);
        HunterTuning tuning = settings.tuning();
        long now = System.currentTimeMillis();
        HunterNode displayed = null;
        for (HunterGrid grid : grids.values()) {
            for (HunterNode node : grid.nodes.values()) {
                scorer.score(node, grid, tuning, now);
                decision.decide(node, grids, client.player.getX(), client.player.getZ(), dimension, tuning, now);
                if (node.decision.equals("WOULD_CHECK") && now - lastNearbyPlayer <= settings.integer("player-cooldown-seconds") * 1000L) {
                    node.decision = "OBSERVE";
                    node.reasons.add("NEARBY_PLAYER_COOLDOWN_NO_CHECK");
                }
                if (node.dimension == dimension && (displayed == null || node.score > displayed.score
                    || node.score == displayed.score && Math.hypot(node.x() - client.player.getX(), node.z() - client.player.getZ())
                        < Math.hypot(displayed.x() - client.player.getX(), displayed.z() - client.player.getZ()))) displayed = node;
                String signature = node.decision + ":" + node.score + ":" + node.reasons.stream()
                    .filter(reason -> !reason.startsWith("M_UTILITY=")).toList();
                if (node.announced.equals(signature)) continue;
                node.announced = signature;
                String message = String.format(Locale.ROOT, "HunterBot %s dim=%s node=%s @ %.0f,%.0f score=%.2f reasons=%s",
                    node.decision, node.dimension, node.id, node.x(), node.z(), node.score, node.reasons);
                log.accept(message);
                if (settings.announcements()) announce.accept(message);
            }
            exploration.refreshFrontier(grid, tuning, now);
        }
        if (displayed != null) {
            latest = displayed.decision + " " + displayed.dimension + " " + displayed.kind + " score=" + String.format(Locale.ROOT, "%.2f", displayed.score);
            latestReasons = List.copyOf(displayed.reasons);
        } else {
            latest = "OBSERVE: waiting for topology";
            latestReasons = List.of();
        }
    }

    public List<String> hudLines() {
        List<String> lines = new ArrayList<>();
        lines.add("HunterBot SHADOW | " + (dimension == null ? "waiting for Overworld or Nether" : dimension));
        if (!server.isEmpty()) {
            for (var entry : memory.server(server).entrySet()) {
                HunterGrid grid = entry.getValue();
                lines.add(entry.getKey() + " vd=" + (grid.measuredVd == 0 ? "unmeasured" : grid.measuredVd)
                    + " nodes=" + grid.nodes.size() + " segments=" + grid.segments.size() + " frontier=" + grid.frontier.size());
            }
        }
        lines.add("Received=" + observed + " | pending windows=" + windows.size());
        lines.add(latest);
        for (String reason : latestReasons) lines.add(reason);
        return List.copyOf(lines);
    }

    public HunterMemory memory() {
        return memory;
    }

    public long observed() {
        return observed;
    }

    public String status() {
        return "shadow: " + latest;
    }

    private long monotone() {
        return System.nanoTime() / 1_000_000;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        MeteorClient.EVENT_BUS.unsubscribe(source);
        MeteorClient.EVENT_BUS.unsubscribe(hud);
        source.clear();
        if (analysis != null) analysis.cancel(true);
        analyzer.shutdownNow();
        try {
            store.save(memory, true);
        } finally {
            store.close();
        }
    }

    private record Window(String server, HunterDimension dimension, int x, int z) {
    }
}
