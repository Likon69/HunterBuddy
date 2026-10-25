package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Clock;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HunterPerceptionLog {
    private static final int START_RADIUS = 16;
    private static final int SCHEMA_VERSION = 2;
    private static HunterPerceptionLog active;
    private final HunterSettings settings;
    private final Clock clock;
    private final TickContext context;
    private final List<HunterPerceptionEvent> pending = new ArrayList<>();
    private final HunterPerceptionReads reads = new HunterPerceptionReads();
    private HunterGrid currentGrid;
    private long dropped;
    private int pendingEntries;
    private HunterDimension dimension;
    private HunterRoute route;
    private int startX;
    private int startZ;
    private HunterDimension startDimension;
    private long sequence = -1;
    private long playerTick = Long.MIN_VALUE;
    private HunterPerceptionEvent.Time frame;

    private HunterPerceptionLog(HunterSettings settings, TickContext context) {
        this.settings = settings;
        this.context = context;
        clock = context.clock();
        frame = new HunterPerceptionEvent.Time(clock.tick(), clock.nowMs(), System.currentTimeMillis(), 0);
        reads.frame(frame);
    }

    static void open(HunterSettings settings, TickContext ctx) {
        close();
        active = new HunterPerceptionLog(settings, ctx);
        HunterPerceptionChunks.install();
        ctx.sampleObserver(HunterPerceptionLog::player);
    }

    static void close() {
        if (active == null) return;
        flush();
        active.clearRegions();
        active.context.sampleObserver(ctx -> {});
        active = null;
    }

    static void flush() {
        if (active == null) return;
        active.drainReads();
        if (active.dropped != 0) {
            active.pending.add(new HunterPerceptionEvent(
                new HunterPerceptionEvent.Time(active.frame.tick(), active.frame.nowMs(), active.frame.epochMs(), active.sequence++),
                HunterPerceptionEvent.Kind.PERCEPTION_GAP, active.dimension, data("reason", "perception buffer full", "dropped", active.dropped)));
            active.dropped = 0;
        }
        if (active.pending.isEmpty()) return;
        active.settings.perceptionSink().accept(List.copyOf(active.pending));
        active.pending.clear();
        active.pendingEntries = 0;
    }

    public static boolean enabled() { return active != null && active.settings.perceptionLog() && active.settings.perceptionAvailable(); }

    static void grid(HunterDimension dimension, HunterGrid grid) {
        if (!enabled() || grid == null || dimension != active.dimension) return;
        if (active.currentGrid == grid) return;
        flush();
        active.clearRegions();
        active.currentGrid = grid;
        for (HunterRegion region : grid.regions.values()) region(grid, region);
    }

    static void region(HunterGrid grid, HunterRegion region) {
        if (!enabled() || active.currentGrid != grid) return;
        if (region.perception == null || region.perception.session != active)
            region.perception = new HunterPerceptionRegion(active.dimension, active);
    }

    static void dimension(HunterDimension dimension) {
        if (active == null) return;
        flush();
        active.clearRegions();
        active.dimension = dimension;
        active.reads.clear();
    }

    private void clearRegions() {
        if (currentGrid == null) return;
        for (HunterRegion region : currentGrid.regions.values()) region.perception = null;
        currentGrid.perceptionReadRegion = null;
        currentGrid = null;
    }

    static void start(HunterRoute route) {
        if (active == null) return;
        active.route = route;
        if (!enabled()) return;
        try {
            active.startX = route.player.feet().getX() >> 4;
            active.startZ = route.player.feet().getZ() >> 4;
            active.startDimension = route.dimension();
            dimension(active.startDimension);
            grid(active.startDimension, route.runtime.regions().grid(active.startDimension));
            active.initial();
        }
        catch (RuntimeException failure) {
            if (active.sequence < 0) active.sequence = 0;
            active.emit(route.dimension(), HunterPerceptionEvent.Kind.PERCEPTION_GAP,
                data("reason", "initial perception snapshot failed", "errorType", failure.getClass().getName()));
        }
        if (active.context.sensors() != null) player(active.context);
        flush();
    }

    private void initial() {
        HunterGrid grid = route.runtime.regions().grid(route.dimension());
        List<Object> known = new ArrayList<>();
        for (int dx = -START_RADIUS; dx <= START_RADIUS; dx++) for (int dz = -START_RADIUS; dz <= START_RADIUS; dz++) {
            int x = startX + dx;
            int z = startZ + dz;
            ChunkEra era = route.navigation.era(grid, startDimension, x, z);
            boolean visited = grid != null && grid.visited(HunterCell.key(x, z));
            HunterCell cell = grid == null ? null : grid.cell(x, z);
            if (era != ChunkEra.UNSEEN || visited || cell != null) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("x", x); item.put("z", z); item.put("era", era); item.put("visited", visited); item.put("cell", cell);
                known.add(item);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("schema", SCHEMA_VERSION);
        data.put("server", route.runtime.world().server());
        data.put("session", route.runtime.world().session());
        data.put("radius", START_RADIUS);
        data.put("x", startX);
        data.put("z", startZ);
        data.put("cells", known);
        data.put("readyRegions", grid == null ? List.of() : List.copyOf(grid.regions.keySet()));
        data.put("settings", settings.values());
        data.put("viewDistance", route.player.viewDistance());
        data.put("route", route.perceptionState());
        data.put("topology", grid == null ? data() : topology(grid));
        sequence = 0;
        emit(startDimension, HunterPerceptionEvent.Kind.PERCEPTION_START, data);
        var client = route.world.client();
        if (client.world == null) return;
        var chunks = client.world.getChunkManager().chunks.chunks;
        for (int i = 0; i < chunks.length(); i++) {
            var chunk = chunks.get(i);
            if (chunk != null) chunk(HunterPerceptionEvent.Kind.CHUNK_IN, startDimension, chunk.getPos().x, chunk.getPos().z);
        }
    }

    static void player(TickContext ctx) {
        if (!enabled() || active.sequence < 0 || active.playerTick == ctx.tick()) return;
        flush();
        active.playerTick = ctx.tick();
        active.frame = new HunterPerceptionEvent.Time(ctx.tick(), active.clock.nowMs(), System.currentTimeMillis(), 0);
        active.reads.frame(active.frame);
        var s = ctx.sensors();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("x", s.x()); data.put("y", s.y()); data.put("z", s.z());
        data.put("yaw", s.yaw()); data.put("pitch", s.pitch());
        data.put("vx", s.velocityX()); data.put("vy", s.velocityY()); data.put("vz", s.velocityZ());
        data.put("onGround", s.onGround()); data.put("gliding", s.gliding());
        data.put("sensors", s);
        if (active.route != null) {
            data.put("viewDistance", active.route.player.viewDistance());
            data.put("paletteChunksEnabled", active.route.player.paletteChunksEnabled());
            data.put("nearbyPlayerMillisLeft", active.route.runtime.nearbyPlayerMillisLeft(active.frame.nowMs()));
        }
        active.emit(HunterDimension.from(s.dimensionKey()), HunterPerceptionEvent.Kind.PLAYER, data);
    }

    static void read(HunterGrid grid, HunterDimension dimension, long key, ChunkEra era) {
        if (!enabled() || active.sequence < 0 || grid == null || dimension != active.dimension) return;
        HunterRegion region = grid.perceptionReadRegion;
        int previous = -1;
        boolean visited = false;
        if (region != null) {
            HunterPerceptionRegion state = state(region);
            if (state == null) return;
            int index = HunterPerceptionRegion.index(key);
            previous = state.era(index, era);
            if (previous == era.ordinal()) return;
            visited = ((region.states[index] & 0xffff) >> 8 & HunterCell.VISITED) != 0;
            if (previous < 0 && !active.outside(dimension, key)) return;
        }
        active.reads.era(dimension, key, era, active.sequence++);
        active.reads.eraDetails(previous, visited);
    }

    private static HunterPerceptionRegion state(HunterRegion region) {
        if (region == null) return null;
        HunterPerceptionRegion state = region.perception;
        if (state == null || state.session != active) return null;
        state.revision(region.revision);
        return state;
    }

    static void cell(HunterRegion region, long key, HunterCell cell) {
        if (!enabled() || active.sequence < 0) return;
        HunterPerceptionRegion state = state(region);
        if (state == null || !state.cell(HunterPerceptionRegion.index(key))) return;
        active.reads.cell(state.dimension, key, cell, active.sequence++);
    }

    static void visitedRead(HunterRegion region, long key, boolean visited) {
        if (!enabled() || active.sequence < 0) return;
        HunterPerceptionRegion state = state(region);
        if (state == null || !state.visited(HunterPerceptionRegion.index(key))) return;
        active.reads.visited(state.dimension, key, visited, active.sequence++);
    }

    static void classified(HunterRegion region, HunterCell old, HunterCell cell, ChunkEra era) {
        if (!enabled() || region.perception == null || region.perception.session != active) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("x", cell.x()); data.put("z", cell.z()); data.put("era", era);
        data.put("oldEra", old == null ? ChunkEra.UNSEEN : old.era());
        data.put("source", "CLASSIFIER"); data.put("cell", cell);
        active.emit(region.perception.dimension, HunterPerceptionEvent.Kind.ERA, data);
    }

    static void visited(HunterRegion region, int x, int z) {
        if (enabled() && region.perception != null && region.perception.session == active)
            active.emit(region.perception.dimension, HunterPerceptionEvent.Kind.VISITED, data("x", x, "z", z, "visited", true));
    }

    public static void chunk(HunterPerceptionEvent.Kind kind, HunterDimension dimension, int x, int z) {
        if (!enabled() || active.route == null || dimension == null) return;
        active.emit(dimension, kind, data("x", x, "z", z));
    }

    static void settingsChanged() {
        if (enabled() && active.route != null) active.emit(active.route.dimension(), HunterPerceptionEvent.Kind.SETTING, active.settings.values());
    }

    static void configurationChanged() {
        if (active == null || active.route == null) return;
        if (active.sequence < 0 && enabled()) start(active.route);
        settingsChanged();
        active.emit(active.route.dimension(), HunterPerceptionEvent.Kind.PERCEPTION_GAP,
            data("reason", "perception-log changed", "enabled", active.settings.perceptionLog()));
        flush();
    }

    static void async(HunterDimension dimension, String source, Object result) {
        if (enabled()) active.emit(dimension, HunterPerceptionEvent.Kind.ASYNC, data("source", source, "result", result));
    }

    static boolean ready(String source, boolean value) {
        if (enabled() && active.route != null) async(active.route.dimension(), source, data("ready", value));
        return value;
    }

    static void mutation(HunterGrid grid, String source, Object result) {
        if (enabled() && active.currentGrid == grid) async(active.dimension, source, result);
    }

    static void failed(HunterDimension dimension, String source, Throwable failure) {
        if (enabled()) async(dimension, source, data("errorType", failure.getClass().getName(), "message", java.util.Objects.toString(failure.getMessage(), "")));
    }

    static Map<String, Object> topology(HunterGrid grid) {
        return data("segments", List.copyOf(grid.segments.values()), "nodes", grid.nodes.values().stream().map(HunterNode::snapshot).toList(),
            "frontiers", new LinkedHashMap<>(grid.frontier), "traversed", java.util.Set.copyOf(grid.traversed),
            "measuredVd", grid.measuredVd, "measuredWidthSamples", grid.measuredWidthSamples);
    }

    static void evicted(HunterGrid grid, long key) {
        HunterRegion region = grid.regions.get(key);
        if (region != null) region.perception = null;
        grid.perceptionReadRegion = null;
        if (enabled() && active.currentGrid == grid) active.emit(active.dimension, HunterPerceptionEvent.Kind.ASYNC,
            data("source", "REGION_OUT", "key", key));
    }

    static Map<String, Object> data(Object... entries) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) data.put((String) entries[i], entries[i + 1]);
        return data;
    }

    private void drainReads() {
        HunterPerceptionBatch batch = reads.drain(HunterPerceptionReads.CAPACITY - pendingEntries);
        if (batch == null) return;
        dropped += batch.dropped;
        if (batch.size() == 0) return;
        pendingEntries += batch.size();
        pending.add(new HunterPerceptionEvent(frame, HunterPerceptionEvent.Kind.KNOWN_READ, dimension, batch));
    }

    private boolean outside(HunterDimension dimension, long key) {
        return dimension != startDimension || Math.abs(HunterCell.x(key) - startX) > START_RADIUS || Math.abs(HunterCell.z(key) - startZ) > START_RADIUS;
    }

    private void emit(HunterDimension dimension, HunterPerceptionEvent.Kind kind, Object data) {
        if (sequence < 0) return;
        drainReads();
        if (pendingEntries >= HunterPerceptionReads.CAPACITY) { dropped++; sequence++; return; }
        pendingEntries++;
        pending.add(new HunterPerceptionEvent(
            new HunterPerceptionEvent.Time(frame.tick(), frame.nowMs(), frame.epochMs(), sequence++), kind, dimension, data));
    }

}
