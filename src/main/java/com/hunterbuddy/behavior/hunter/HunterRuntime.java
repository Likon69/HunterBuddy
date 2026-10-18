package com.hunterbuddy.behavior.hunter;

import com.google.gson.Gson;
import com.hunterbuddy.behavior.mc.WorldReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;

public final class HunterRuntime implements AutoCloseable {
    private final MinecraftClient client = MinecraftClient.getInstance();
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final Consumer<String> announce;
    private final HunterMemoryStore store;
    private final CompletableFuture<HunterMemory> loading;
    private final HunterRegionCache cache;
    private HunterMemory memory;
    private final HunterPerception perception = new HunterPerception();
    private final HunterSignalPerception signalPerception;
    private final HunterSignalSource signalSource;
    private final Deque<PendingSignals> waitingSignals = new ArrayDeque<>();
    private final Deque<Pending> waiting = new ArrayDeque<>();
    private final HunterArrivalTracker arrivals = new HunterArrivalTracker();
    private final HunterExploration exploration = new HunterExploration();
    private final HunterShadows shadows;
    private final HunterScorer scorer = new HunterScorer();
    private final HunterDecision decision = new HunterDecision();
    private final HunterRadiusEstimate estimates = new HunterRadiusEstimate();
    private final HunterOwnPassages ownPassages = new HunterOwnPassages();
    private final HunterChunkSource source;
    private final HunterHud hud;
    private final HunterWaypoints waypoints;
    private final HunterFallbackReader fallbacks;
    private final ExecutorService analyzer = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-topology");
        thread.setDaemon(true);
        return thread;
    });
    private final Deque<Window> windows = new ArrayDeque<>();
    private final Set<Window> queued = new HashSet<>();
    private final Map<HunterDimension, Long> lastTrace = new EnumMap<>(HunterDimension.class);
    private Future<HunterTopologyResult> analysis;
    private Window analyzing;
    private CompletableFuture<Void> saving = CompletableFuture.completedFuture(null);
    private String server = "";
    private HunterDimension dimension;
    private int worldId;
    private int connectionId;
    private int session;
    private long observed;
    private long dropped;
    private long lastAnalysis;
    private long lastSave;
    private long lastDecision;
    private long lastMetrics;
    private long lastNearbyPlayer;
    private String latest = "OBSERVE: waiting for topology";
    private List<String> latestReasons = List.of();
    private List<String> pilotLines = List.of();
    private List<String> checkLines = List.of();
    private List<HunterRadiusEstimate.Estimate> radiusEstimates = List.of();
    private boolean closed;
    private boolean waypointEnabled;

    public HunterRuntime(HunterSettings settings, Consumer<String> log, Consumer<String> announce) {
        this.settings = settings;
        this.log = log;
        this.announce = announce;
        store = new HunterMemoryStore(MeteorClient.FOLDER.toPath().resolve("hunterbuddy/hunter-memory.json"), log);
        loading = store.load();
        cache = new HunterRegionCache(store, settings, log);
        signalPerception = new HunterSignalPerception(settings.integer("pending-signals"), log);
        signalSource = new HunterSignalSource(client, signalPerception, settings);
        source = new HunterChunkSource(client, this::receive);
        hud = new HunterHud(settings, this::hudLines);
        waypoints = new HunterWaypoints(log);
        shadows = new HunterShadows(log);
        fallbacks = new HunterFallbackReader(this, settings, new WorldReader(client));
    }

    public void start() {
        bind();
        MeteorClient.EVENT_BUS.subscribe(source);
        MeteorClient.EVENT_BUS.subscribe(hud);
        MeteorClient.EVENT_BUS.subscribe(signalSource);
        log.accept("HunterBot mode=" + (settings.autopilot() ? "PILOT" : "SHADOW") + "; thresholds marked M are estimates; portalCheck=" + settings.portalCheck());
    }

    private boolean bind() {
        if (client.world == null || client.player == null || client.getNetworkHandler() == null) {
            source.clear();
            signalSource.clear();
            arrivals.clear();
            lastTrace.clear();
            dimension = null;
            worldId = 0;
            return false;
        }
        HunterDimension next = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        if (next == null) { source.clear(); signalSource.clear(); dimension = null; worldId = 0; return false; }
        int nextWorld = System.identityHashCode(client.world);
        int nextConnection = System.identityHashCode(client.getNetworkHandler().getConnection());
        if (nextWorld != worldId || nextConnection != connectionId) {
            boolean connectionChanged = nextConnection != connectionId;
            String nextServer = client.getCurrentServerEntry() != null ? client.getCurrentServerEntry().address
                : client.getServer() == null ? "local" : client.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().toString();
            if (memory != null && !server.isEmpty()) {
                memory.server(server).forEach((dim, grid) -> cache.finish(server, dim, grid));
                if (!server.equals(nextServer)) { cache.retire(server); memory.retire(server); }
            }
            server = nextServer;
            dimension = next;
            worldId = nextWorld;
            connectionId = nextConnection;
            session++;
            arrivals.clear();
            lastTrace.clear();
            if (connectionChanged) lastNearbyPlayer = 0;
            windows.clear();
            queued.clear();
            waiting.clear();
            waitingSignals.clear();
            arrivals.move(client.player.getChunkPos().x, client.player.getChunkPos().z, client.options.getClampedViewDistance(), monotone());
            source.bootstrap();
            signalSource.bind(session, dimension);
        }
        return true;
    }

    private void receive(WorldChunk chunk, boolean received) {
        if (closed || !bind() || chunk.getWorld() != client.world) return;
        HunterGrid grid = grid();
        HunterCell known = grid == null ? null : grid.cell(chunk.getPos().x, chunk.getPos().z);
        if (!received && known != null && known.has(HunterCell.FIRST_RECEIPT)) return;
        if (perception.full(settings.integer("pending-chunks") - waiting.size())) { dropped++; return; }
        HunterArrivalTracker.Estimate timing = received ? arrivals.estimate(chunk.getPos().x, chunk.getPos().z, monotone(),
            settings.integer("memory-delay-ms"), settings.integer("generation-delay-ms"))
            : new HunterArrivalTracker.Estimate(-1, HunterCell.Arrival.UNKNOWN, HunterArrivalTracker.Origin.UNKNOWN);
        long start = System.nanoTime();
        HunterChunkSnapshot snapshot = HunterChunkSnapshot.capture(server, dimension, session, chunk, timing, received);
        if (grid != null && received) grid.measurements.capture(System.nanoTime() - start);
        perception.submit(snapshot, settings.integer("palette-sections"));
    }

    private void merge(HunterChunkClassifier.Observation observation) {
        merge(observation, 0);
    }

    private void merge(HunterChunkClassifier.Observation observation, int passes) {
        if (observation.session() != session || observation.dimension() != dimension || !observation.server().equals(server)) return;
        HunterGrid grid = grid();
        HunterCell cell = observation.cell();
        if (grid == null || !cache.ready(server, dimension, grid, cell.x(), cell.z())) {
            if (passes < settings.integer("waiting-passes") && waiting.size() < settings.integer("pending-chunks")) waiting.addLast(new Pending(observation, passes + 1));
            else dropped++;
            return;
        }
        HunterCell previous = grid.cell(cell.x(), cell.z());
        if (!observation.received() && previous != null) {
            grid.region(cell.x(), cell.z()).lockFirstReceipt(cell);
            return;
        }
        grid.put(cell);
        signalPerception.chunks(session, dimension, observation.signals(), settings.signalPolicy());
        HunterCell stored = grid.cell(cell.x(), cell.z());
        if (observation.received()) observed++;
        grid.measurements.sample(cell.era(), observation.measurement());
        if (cell.era() == ChunkEra.OLD_112 && stored.has(HunterCell.OLD_FIRST_LOAD_OTHER)
            && (previous == null || !previous.has(HunterCell.FIRST_RECEIPT))) {
            log.accept("HunterBot OLD_112_FIRST_LOAD_BY_OTHER dim=" + dimension + " chunk=" + cell.x() + "," + cell.z() + " weight=0");
        }
        if (dimension == HunterDimension.NETHER) {
            var sample = observation.measurement();
            double agreement = sample.matches() / (double) Math.max(1, sample.compared());
            double threshold = settings.decimal("bedrock-agreement");
            if (cell.era() == ChunkEra.OLD_112 ? agreement < threshold : agreement > threshold) {
                log.accept(String.format(Locale.ROOT, "HunterBot BEDROCK_CONTRADICTION dim=NETHER chunk=%d,%d era=%s agreement=%.6f matches=%d/%d",
                    cell.x(), cell.z(), cell.era(), agreement, sample.matches(), sample.compared()));
            }
        }
        String portalId = "seen:" + cell.x() + ":" + cell.z();
        HunterPortal known = grid.portals.get(portalId);
        grid.removePortal(portalId);
        if (observation.activePortal() != null) {
            var pos = observation.activePortal();
            boolean unchanged = known != null && known.x() == pos.getX() && known.y() == pos.getY() && known.z() == pos.getZ();
            HunterPortal portal = new HunterPortal(portalId, pos.getX(), pos.getY(), pos.getZ(), HunterPortal.Source.OBSERVED, cell.seenAt(),
                unchanged ? known.marker() : HunterPortal.Marker.UNREAD, unchanged ? known.origin() : null);
            grid.putPortal(portal);
            if (portal.marker() == HunterPortal.Marker.UNREAD) fallbacks.request(dimension, session, portalId, pos, true);
        }
        for (HunterNode node : grid.nodeIndex.query(cell.x() - 8, cell.z() - 8, cell.x() + 8, cell.z() + 8)) grid.changedNodes.add(node.id);
        dirty(cell.x(), cell.z());
    }

    private void dirty(int x, int z) {
        Window window = new Window(server, dimension, session, Math.floorDiv(x, 32) * 32 + 16, Math.floorDiv(z, 32) * 32 + 16);
        if (queued.size() < 64 && queued.add(window)) windows.addLast(window);
    }

    public void tick(long tick) {
        if (closed) return;
        if (memory == null && loading.isDone()) {
            try { memory = loading.join(); }
            catch (RuntimeException ex) { throw new IllegalStateException("Hunter memory unavailable; original file preserved", ex); }
        }
        boolean available = bind();
        if (available && memory != null) {
            int x = client.player.getChunkPos().x;
            int z = client.player.getChunkPos().z;
            cache.tick(memory, server, dimension, x, z);
            cache.tick(memory, server, dimension.opposite(), (int) Math.floor(dimension.project(client.player.getX()) / 16),
                (int) Math.floor(dimension.project(client.player.getZ()) / 16));
            arrivals.move(x, z, client.options.getClampedViewDistance(), monotone());
            source.poll();
            signalSource.poll();
            perception.drain(settings.integer("results-per-tick"), this::merge, log);
            signalPerception.drain(settings.integer("results-per-tick"), batch -> mergeSignals(batch, 0));
            int count = Math.min(waiting.size(), settings.integer("results-per-tick"));
            for (int i = 0; i < count; i++) {
                Pending pending = waiting.removeFirst();
                merge(pending.observation(), pending.passes());
            }
            int signalCount = Math.min(waitingSignals.size(), settings.integer("results-per-tick"));
            for (int i = 0; i < signalCount; i++) {
                PendingSignals pending = waitingSignals.removeFirst();
                mergeSignals(pending.batch(), pending.passes());
            }
            fallbacks.tick(dimension, session);
            HunterGrid grid = grid();
            long key = HunterCell.key(x, z);
            if (cache.ready(server, dimension, grid, x, z)) {
                Long previous = lastTrace.put(dimension, key);
                if (previous == null || previous != key) exploration.trace(grid, dimension, previous == null ? key : previous, key, settings.tuning(), System.currentTimeMillis());
            }
            if (client.world.getPlayers().stream().anyMatch(player -> player != client.player
                && player.squaredDistanceTo(client.player) <= (double) settings.integer("player-radius") * settings.integer("player-radius"))) {
                lastNearbyPlayer = System.currentTimeMillis();
            }
        }
        finishAnalysis();
        if (memory != null && analysis == null && !windows.isEmpty() && tick - lastAnalysis >= settings.integer("analysis-ticks")) {
            lastAnalysis = tick;
            submitAnalysis();
        }
        if (available && memory != null && tick - lastDecision >= 20) {
            lastDecision = tick;
            evaluate();
            if (settings.waypoints()) {
                if (!waypointEnabled) memory.server(server).values().forEach(grid -> grid.nodes.values().stream()
                    .filter(node -> node.kind == HunterNode.Kind.SQUARE || node.kind == HunterNode.Kind.END)
                    .forEach(node -> grid.waypointChanges.add(node.id)));
                waypoints.sync(dimension, grid());
            } else memory.server(server).values().forEach(grid -> { grid.waypointChanges.clear(); grid.waypointRemoved.clear(); });
            waypointEnabled = settings.waypoints();
        }
        if (memory != null && tick - lastSave >= settings.integer("save-ticks")) {
            if (!server.isEmpty()) memory.server(server).forEach((dim, grid) -> cache.flush(server, dim, grid));
            if (saving.isDone()) {
                try { saving.join(); } catch (RuntimeException ex) { log.accept("HunterBot SUMMARY_SAVE_FAILED " + ex.getMessage()); }
                saving = store.save(memory.snapshot());
            }
            lastSave = tick;
        }
        if (available && memory != null && tick - lastMetrics >= 200) {
            lastMetrics = tick;
            log.accept("HunterBot TIMING dim=" + dimension + " " + grid().measurements.timing() + " dropped=" + dropped);
            for (ChunkEra era : ChunkEra.values()) log.accept("HunterBot SHADOW_ERA dim=" + dimension + " " + grid().measurements.era(era));
            log.accept("HunterBot SIGNAL_TOTALS dim=" + dimension + " counts=" + grid().signalCounts.snapshot()
                + " dropped=" + (signalSource.dropped() + signalPerception.dropped()));
            radiusEstimates.forEach(estimate -> log.accept("HunterBot " + estimate.describe(dimension)));
        }
    }

    private void mergeSignals(HunterSignalPerception.Batch batch, int passes) {
        if (batch.session() != session || batch.dimension() != dimension) return;
        HunterGrid grid = grid();
        if (grid == null) return;
        HunterSignalPolicy policy = settings.signalPolicy();
        List<HunterSignal> blocked = new ArrayList<>();
        for (HunterSignal signal : batch.signals()) {
            if (!cache.ready(server, dimension, grid, signal.chunkX(), signal.chunkZ())) { blocked.add(signal); continue; }
            HunterCell cell = grid.cell(signal.chunkX(), signal.chunkZ());
            HunterSignal current = signal.era() == ChunkEra.UNSEEN && cell != null ? signal.withEra(cell.era()) : signal;
            if (grid.putSignal(current, policy.regionLimit())) log.accept("HunterBot SIGNAL_NEW kind=" + current.kind()
                + " dim=" + dimension + " chunk=" + current.chunkX() + "," + current.chunkZ() + " count=" + current.count()
                + " example=" + current.x() + "," + current.y() + "," + current.z() + " era=" + current.era()
                + " weight=" + policy.weight(current.kind()) + " mode=" + (current.kind().live ? "LIVE" : "DURABLE"));
        }
        if (!blocked.isEmpty()) {
            if (passes < settings.integer("waiting-passes") && waitingSignals.size() < settings.integer("pending-signals")) {
                waitingSignals.addLast(new PendingSignals(new HunterSignalPerception.Batch(batch.session(), batch.dimension(), List.copyOf(blocked)), passes + 1));
            } else dropped += blocked.size();
        }
    }

    private void submitAnalysis() {
        analyzing = windows.removeFirst();
        queued.remove(analyzing);
        Window window = analyzing;
        if (window.session() != session) { analyzing = null; return; }
        HunterGrid grid = memory.server(window.server()).get(window.dimension());
        HunterTuning tuning = settings.tuning();
        Map<Long, HunterCell> cells = grid.cells(window.x(), window.z(), tuning.radius());
        int vd = grid.measuredVd;
        long now = System.currentTimeMillis();
        analysis = analyzer.submit(() -> new HunterTopology().analyze(window.dimension(), cells, window.x(), window.z(), vd, tuning, now));
    }

    private void finishAnalysis() {
        if (analysis == null || !analysis.isDone()) return;
        try {
            HunterTopologyResult result = analysis.get();
            if (analyzing.session() != session || memory == null) return;
            HunterGrid grid = memory.server(analyzing.server()).get(result.dimension());
            exploration.merge(grid, ownPassages.exclude(result, memory.server(analyzing.server())), settings.tuning(),
                settings.integer("metadata-per-region"), System.currentTimeMillis(), log);
            int previous = grid.measuredVd;
            exploration.measureVd(grid, settings.integer("min-width-samples"));
            if (grid.measuredVd != previous) log.accept("HunterBot MEASURED_VD dim=" + result.dimension() + " vd=" + grid.measuredVd
                + " width=" + (2 * grid.measuredVd + 1) + " samples=" + grid.measuredWidthSamples + " expected112Width=9 measurementOnly=true");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.accept("HunterBot WINDOW_DROPPED interrupted " + analyzing);
        } catch (ExecutionException | RuntimeException ex) { log.accept("HunterBot WINDOW_DROPPED " + analyzing + " reason=" + ex.getMessage()); }
        finally { analysis = null; analyzing = null; }
    }

    private void evaluate() {
        Map<HunterDimension, HunterGrid> grids = memory.server(server);
        HunterTuning tuning = settings.tuning();
        long now = System.currentTimeMillis();
        HunterNode displayed = null;
        for (var entry : grids.entrySet()) {
            HunterGrid grid = entry.getValue();
            Set<String> selected = new LinkedHashSet<>(grid.changedNodes);
            if (entry.getKey() == dimension) {
                int x = client.player.getChunkPos().x;
                int z = client.player.getChunkPos().z;
                grid.nodeIndex.query(x - 16, z - 16, x + 16, z + 16).stream()
                    .sorted(java.util.Comparator.comparingLong(node -> node.evaluatedAt)).forEach(node -> selected.add(node.id));
            }
            int count = 0;
            for (String id : selected) {
                if (count++ >= settings.integer("node-budget")) break;
                grid.changedNodes.remove(id);
                HunterNode node = grid.nodes.get(id);
                if (node == null) continue;
                node.evaluatedAt = now;
                shadows.update(node, grids);
                scorer.score(node, grids, tuning, settings.signalPolicy(), now);
                decision.decide(node, grids, client.player.getX(), client.player.getZ(), dimension, tuning, settings.signalPolicy(), now);
                if (node.decision.equals("WOULD_CHECK") && now - lastNearbyPlayer <= settings.integer("player-cooldown-seconds") * 1000L) {
                    node.decision = "OBSERVE";
                    node.reasons.add("NEARBY_PLAYER_COOLDOWN_NO_CHECK");
                }
                if (node.dimension == dimension && (displayed == null || node.score > displayed.score)) displayed = node;
                String signature = node.decisionSignature();
                if (node.announced.equals(signature)) continue;
                node.announced = signature;
                grid.touch(node.chunkX, node.chunkZ);
                String message = String.format(Locale.ROOT, "HunterBot %s dim=%s node=%s @ %.0f,%.0f score=%.2f reasons=%s",
                    node.decision, node.dimension, node.id, node.x(), node.z(), node.score, node.reasons);
                log.accept(message);
                if (settings.announcements()) announce.accept(message);
            }
        }
        if (displayed != null) {
            latest = displayed.decision + " " + displayed.kind + " score=" + String.format(Locale.ROOT, "%.2f", displayed.score);
            latestReasons = List.copyOf(displayed.reasons);
        }
        radiusEstimates = estimates.of(grids.get(dimension).squareCounts, tuning.squareSides(), settings.integer("radius-samples"));
    }

    public List<String> hudLines() {
        List<String> lines = new ArrayList<>();
        lines.add("HunterBot " + (settings.autopilot() ? "PILOT" : "SHADOW") + " | " + (dimension == null ? "waiting" : dimension));
        HunterGrid grid = grid();
        if (grid != null) {
            lines.add("vd=" + (grid.measuredVd == 0 ? "unmeasured" : grid.measuredVd) + " nodes=" + grid.nodes.size()
                + " segments=" + grid.segments.size() + " frontier=" + grid.frontier.size() + " regions=" + grid.regions.size());
            lines.add("M1 sides=" + grid.squareCounts);
            radiusEstimates.forEach(estimate -> lines.add(estimate.describe(dimension)));
            lines.add("Signals=" + grid.signalCounts.totals());
            if (grid.lastSignal != null) lines.add("Last signal=" + grid.lastSignal.kind() + " @" + grid.lastSignal.x()
                + "," + grid.lastSignal.y() + "," + grid.lastSignal.z() + " era=" + grid.lastSignal.era());
            lines.add(grid.measurements.timing());
            if (dimension == HunterDimension.NETHER) for (ChunkEra era : ChunkEra.values()) {
                if (era != ChunkEra.UNSEEN) lines.add(grid.measurements.era(era));
            }
        }
        lines.add("Received=" + observed + " dropped=" + dropped + " pending windows=" + windows.size());
        lines.addAll(pilotLines);
        lines.addAll(checkLines);
        if (checkLines.isEmpty()) lines.add("Portal check=" + (settings.portalCheck() ? "waiting for candidate" : "disabled"));
        HunterGrid checks = grid(HunterDimension.NETHER);
        if (checks != null) lines.add("Checks=" + checks.checkStats.performed + " refused=" + checks.checkStats.refused
            + " last=" + checks.checkStats.lastResult + " meanSeconds=" + checks.checkStats.meanSeconds);
        lines.add(latest);
        lines.addAll(latestReasons.stream().limit(8).toList());
        if (latestReasons.size() > 8) lines.add("Additional reasons=" + (latestReasons.size() - 8));
        return List.copyOf(lines);
    }

    public HunterGrid grid() { return memory == null || dimension == null ? null : memory.server(server).get(dimension); }
    public HunterGrid grid(HunterDimension dim) { return memory == null ? null : memory.server(server).get(dim); }
    public String server() { return server; }
    public boolean playerCooldown() { return System.currentTimeMillis() - lastNearbyPlayer < settings.integer("player-cooldown-seconds") * 1000L; }
    public void checkLines(List<String> lines) { checkLines = List.copyOf(lines); }
    public boolean checkAreaReady(HunterCheckPoint point) {
        boolean ready = true;
        for (HunterDimension dim : HunterDimension.values()) {
            double scale = dim == HunterDimension.OVERWORLD ? 8 : 1;
            int radius = dim == HunterDimension.OVERWORLD ? 128 : 32;
            for (int dx : new int[] {-radius, radius}) for (int dz : new int[] {-radius, radius}) {
                ready &= cache.ready(server, dim, grid(dim), (int) Math.floor((point.x() * scale + dx) / 16),
                    (int) Math.floor((point.z() * scale + dz) / 16));
            }
        }
        return ready;
    }
    public boolean regionReady(HunterDimension dim, double x, double z) {
        return cache.ready(server, dim, grid(dim), (int) Math.floor(x / 16), (int) Math.floor(z / 16));
    }
    public void rememberPortal(HunterDimension dim, HunterPortal portal) {
        if (!regionReady(dim, portal.x(), portal.z())) {
            log("PORTAL_NOT_REMEMBERED id=" + portal.id() + " dimension=" + dim + " reason=region not resident");
            return;
        }
        HunterPortal known = grid(dim).portals.get(portal.id());
        if (known != null && portal.marker() == HunterPortal.Marker.UNREAD && known.marker() != HunterPortal.Marker.UNREAD) {
            portal = portal.withVerdict(known.marker(), known.origin());
        }
        grid(dim).putPortal(portal);
    }
    public void readFrame(HunterDimension dim, String id, BlockPos at, boolean lit) { fallbacks.request(dim, session, id, at, lit); }
    public void pin(String name, HunterDimension dim, int x, int z) { waypoints.pin(name, dim, x, z); }
    public void forgetSourcePortal(HunterCheckContext check) {
        HunterGrid grid = grid(HunterDimension.NETHER);
        grid.portals.values().stream().filter(portal -> check.sourcePortal.contains(new HunterCheckPoint(portal.x(), portal.y(), portal.z()).block()))
            .map(HunterPortal::id).toList().forEach(grid::removePortal);
    }
    public void portalHit(HunterCheckContext check) {
        String message = "PORTAL_HIT destination=" + check.destination + " result=" + check.result + " check=" + check.id;
        log(message);
        announce.accept("HunterBot " + message);
        waypoints.hit(check.id, check.destination);
    }
    public void portalSeen(HunterCheckContext check, int index) {
        HunterPortalSighting sighting = check.sightings.get(index);
        var pos = sighting.position().block();
        log("PORTAL_SEEN_NEAR_ARRIVAL check=" + check.id + " pos=" + pos.getX() + "," + pos.getY() + "," + pos.getZ()
            + " lit=" + sighting.lit() + " corners=" + sighting.corners());
        waypoints.seen(check.id + ":" + index, sighting.position());
    }
    public CompletableFuture<Void> persistCheck(HunterCheckContext check, boolean complete) {
        HunterGrid grid = grid(HunterDimension.NETHER);
        HunterCheckRecord record = check.record();
        if (complete && !check.committed) {
            grid.checkStats.complete(record, settings.decimal("portal-cost-alpha"));
            check.committed = true;
            memory.server(server).values().forEach(value -> value.changedNodes.addAll(value.nodes.keySet()));
        }
        long key = HunterRegion.key((int) Math.floor(record.nether().x() / 16), (int) Math.floor(record.nether().z() / 16));
        if (!grid.regions.containsKey(key)) {
            log("PORTAL_CHECK_UNSAVED " + new Gson().toJson(record));
            return store.save(memory.snapshot());
        }
        grid.putCheck(record);
        CompletableFuture<Void> region = store.save(server, HunterDimension.NETHER, key, grid.snapshot(key));
        return CompletableFuture.allOf(region, store.save(memory.snapshot()));
    }
    public HunterDimension dimension() { return dimension; }
    public HunterMemory memory() { return memory; }
    public long observed() { return observed; }
    public String status() { return (settings.autopilot() ? "pilot: " : "shadow: ") + latest; }
    public void pilotLines(List<String> lines) { pilotLines = List.copyOf(lines); }
    public void log(String message) { log.accept("HunterBot " + message); }
    public boolean loadAt(int x, int z) { return grid() != null && cache.ready(server, dimension, grid(), x, z); }
    public CompletableFuture<HunterFrontier> savedFrontier(double x, double z, Set<String> excluded) {
        return store.frontier(server, dimension, x, z, Set.copyOf(excluded));
    }
    public void complete(HunterSegment segment) {
        store.complete(server, dimension, segment).exceptionally(ex -> {
            log.accept("HunterBot BRANCH_SAVE_FAILED reason=" + ex.getMessage());
            return null;
        });
    }

    private long monotone() { return System.nanoTime() / 1_000_000; }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        MeteorClient.EVENT_BUS.unsubscribe(source);
        MeteorClient.EVENT_BUS.unsubscribe(hud);
        MeteorClient.EVENT_BUS.unsubscribe(signalSource);
        signalSource.clear();
        signalPerception.close();
        source.clear();
        perception.close();
        if (analysis != null) analysis.cancel(true);
        analyzer.shutdownNow();
        if (memory != null) {
            if (!server.isEmpty()) memory.server(server).forEach((dim, grid) -> cache.finish(server, dim, grid));
            store.save(memory.snapshot());
        }
        store.close();
    }

    private record Window(String server, HunterDimension dimension, int session, int x, int z) {}
    private record Pending(HunterChunkClassifier.Observation observation, int passes) {}
    private record PendingSignals(HunterSignalPerception.Batch batch, int passes) {}
}
