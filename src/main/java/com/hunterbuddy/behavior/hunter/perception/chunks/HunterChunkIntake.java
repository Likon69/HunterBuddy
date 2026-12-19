package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaColumns;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaFall;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalIntake;
import com.hunterbuddy.behavior.hunter.route.composition.HunterArrivalTracker;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;


public final class HunterChunkIntake implements AutoCloseable {
    private final Minecraft client;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterSignalIntake signals;
    private final HunterAnalysis analysis;
    private final BooleanSupplier closed;
    private final BooleanSupplier bind;
    private final BiConsumer<String, BlockPos> readPortal;
    private final HunterPerception perception = new HunterPerception();
    private HunterUserPortals userPortals;
    private final HunterArrivalTracker arrivals = new HunterArrivalTracker();
    private final HunterChunkSource source;
    private final HunterLavaFall lavaFall;
    private final HunterLavaColumns lavaColumns;
    private final Deque<Pending> waiting = new ArrayDeque<>();
    private long observed;
    private long dropped;
    private static final long DROP_NOTE_MILLIS = 10_000;
    private boolean originKnown;
    private int originX;
    private int originZ;
    private long droppedSinceNote;
    private long lastDropNote = Long.MIN_VALUE;

    public HunterChunkIntake(Minecraft client, HunterSettings settings, Consumer<String> log, HunterWorldSession world,
                            HunterRegionMemory regions, HunterSignalIntake signals, HunterAnalysis analysis,
                            BooleanSupplier closed, BooleanSupplier bind, BiConsumer<String, BlockPos> readPortal) {
        this.client = client;
        this.settings = settings;
        this.log = log;
        this.world = world;
        this.regions = regions;
        this.signals = signals;
        this.analysis = analysis;
        this.closed = closed;
        this.bind = bind;
        this.readPortal = readPortal;
        lavaColumns = new HunterLavaColumns();
        lavaFall = new HunterLavaFall(log, settings::lavaFallLog, lavaColumns);
        source = new HunterChunkSource(client, this::receive);
    }

    public HunterChunkSource source() { return source; }
    public void userPortals(HunterUserPortals users) { userPortals = users; }
    public void poll() { source.poll(); }
    public void bootstrap() { source.bootstrap(); }
    public void clear() { source.clear(); }
    public void clearArrivals() { arrivals.clear(); }
    public void clearWaiting() { waiting.clear(); }
    public void move(int x, int z) { arrivals.move(x, z, client.options.getEffectiveRenderDistance(), monotone()); }
    public void drain() { perception.drain(settings.integer("results-per-tick"), this::merge, log); }
    public long observed() { return observed; }
    public long dropped() { return dropped; }

    public void mergeWaiting() {
        int count = Math.min(waiting.size(), settings.integer("results-per-tick"));
        for (int i = 0; i < count; i++) {
            Pending pending = waiting.removeFirst();
            merge(pending.observation(), pending.passes());
        }
    }

    private void receive(LevelChunk chunk, boolean received) {
        if (closed.getAsBoolean() || !bind.getAsBoolean() || chunk.getLevel() != client.level) return;
        HunterGrid grid = regions.grid();
        if (!originKnown) {
            originKnown = true;
            originX = chunk.getPos().x();
            originZ = chunk.getPos().z();
        }
        if (grid != null) grid.loaded(HunterCell.key(chunk.getPos().x(), chunk.getPos().z()));
        HunterCell known = grid == null ? null : grid.cell(chunk.getPos().x(), chunk.getPos().z());
        if (!received && known != null && known.has(HunterCell.FIRST_RECEIPT)) return;
        if (perception.full(settings.integer("pending-chunks") - waiting.size())) { noteDrop(chunk); return; }
        HunterArrivalTracker.Estimate timing = received ? arrivals.estimate(chunk.getPos().x(), chunk.getPos().z(), monotone(),
            settings.integer("memory-delay-ms"), settings.integer("generation-delay-ms"))
            : new HunterArrivalTracker.Estimate(-1, HunterCell.Arrival.UNKNOWN, HunterArrivalTracker.Origin.UNKNOWN);
        if (received && (known == null || !known.has(HunterCell.FIRST_RECEIPT))) lavaFall.read(chunk, world.dimension(), known == null ? ChunkEra.UNSEEN : known.era(), timing.arrival().name());
        long start = System.nanoTime();
        HunterChunkSnapshot snapshot = HunterChunkSnapshot.capture(world.server(), world.dimension(), world.session(), chunk, timing, received);
        if (grid != null && received) grid.measurements().capture(System.nanoTime() - start);
        perception.submit(snapshot, settings.integer("palette-sections"));
    }

    public HunterLavaColumns lavaColumns() { return lavaColumns; }

    private void noteDrop(LevelChunk chunk) {
        dropped++;
        droppedSinceNote++;
        long now = System.nanoTime() / 1_000_000;
        boolean first = lastDropNote == Long.MIN_VALUE;
        if (!first && now - lastDropNote < DROP_NOTE_MILLIS) return;
        log.accept("DROPPED_CHUNK " + (first ? "first" : "count=" + droppedSinceNote) + " rel=" + (chunk.getPos().x() - originX) + ","
            + (chunk.getPos().z() - originZ) + " loaded=yes analysed=no total=" + dropped);
        lastDropNote = now;
        droppedSinceNote = 0;
    }

    private void merge(HunterChunkClassifier.Observation observation) {
        merge(observation, 0);
    }

    private void merge(HunterChunkClassifier.Observation observation, int passes) {
        if (observation.session() != world.session() || observation.dimension() != world.dimension() || !observation.server().equals(world.server())) return;
        HunterGrid grid = regions.grid();
        HunterCell cell = observation.cell();
        if (grid == null || !regions.ready(world.dimension(), grid, cell.x(), cell.z())) {
            if (passes < settings.integer("waiting-passes") && waiting.size() < settings.integer("pending-chunks")) waiting.addLast(new Pending(observation, passes + 1));
            else dropped++;
            return;
        }
        HunterCell previous = grid.cell(cell.x(), cell.z());
        boolean reclassified = previous != null && previous.era() == ChunkEra.MODERN_UNCERTAIN
            && previous.palette() == PaletteState.LINEAR && cell.era() != previous.era();
        if (!observation.received() && previous != null && !reclassified) {
            grid.region(cell.x(), cell.z()).lockFirstReceipt(cell);
            return;
        }
        grid.put(cell);
        signals.chunks(world.session(), world.dimension(), observation.signals(), settings.signalPolicy());
        HunterCell stored = grid.cell(cell.x(), cell.z());
        if (observation.received()) {
            observed++;
            grid.census().noteTrailCell(stored.era());
        }
        grid.measurements().sample(cell.era(), observation.measurement());
        if (cell.era() == ChunkEra.OLD_112 && stored.has(HunterCell.OLD_FIRST_LOAD_OTHER)
            && (previous == null || !previous.has(HunterCell.FIRST_RECEIPT))) {
            log.accept("HunterBot OLD_112_FIRST_LOAD_BY_OTHER dim=" + world.dimension() + " chunk=" + cell.x() + "," + cell.z() + " weight=0");
        }
        if (world.dimension() == HunterDimension.NETHER) {
            var sample = observation.measurement();
            double agreement = sample.matches() / (double) Math.max(1, sample.compared());
            double threshold = settings.decimal("bedrock-agreement");
            if (cell.era() == ChunkEra.OLD_112 ? agreement < threshold : agreement > threshold) {
                log.accept(String.format(Locale.ROOT, "HunterBot BEDROCK_CONTRADICTION dim=NETHER chunk=%d,%d era=%s agreement=%.6f matches=%d/%d",
                    cell.x(), cell.z(), cell.era(), agreement, sample.matches(), sample.compared()));
            }
        }
        String portalId = "seen:" + cell.x() + ":" + cell.z();
        if (observation.activePortal() == null) grid.removePortal(portalId);
        if (observation.activePortal() != null) {
            var pos = observation.activePortal();
            HunterPortal portal = new HunterPortalFrames(new WorldReader(client), message -> log.accept("HunterBot " + message), userPortals).observe(grid, pos, cell.seenAt());
            if (portal != null && portal.source() == HunterPortal.Source.OBSERVED && portal.marker() != HunterPortal.Marker.FLOATING) {
                if (portal.marker() == HunterPortal.Marker.UNREAD) readPortal.accept(portal.id(), HunterPortalGeometry.portalPoint(portal));
            }
        }
        for (HunterNode node : grid.nodeIndex().query(cell.x() - 8, cell.z() - 8, cell.x() + 8, cell.z() + 8)) grid.noteNodeChanged(node.id());
        analysis.dirty(cell.x(), cell.z());
    }

    private long monotone() { return System.nanoTime() / 1_000_000; }

    @Override
    public void close() { source.clear(); perception.close(); }

    private record Pending(HunterChunkClassifier.Observation observation, int passes) {}
}
