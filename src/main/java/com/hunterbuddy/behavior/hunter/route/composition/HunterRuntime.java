package com.hunterbuddy.behavior.hunter.route.composition;

import java.util.List;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapVeil;
import com.hunterbuddy.behavior.hunter.flight.following.HunterPathBlockage;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRegistry;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterEvaluation;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterFallbackReader;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPresence;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterLogRouter;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterRepeatedLines;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTraceFiles;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterLogBuffer;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterTickClock;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.map.minimap.HunterMinimapHud;
import com.hunterbuddy.behavior.hunter.map.screen.HunterDisplay;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.perception.chunks.HunterAnalysis;
import com.hunterbuddy.behavior.hunter.perception.chunks.HunterChunkIntake;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundWatch;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalIntake;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.MinecraftClient;

public final class HunterRuntime implements AutoCloseable, HunterRouteRuntime {
    private final MinecraftClient client = MinecraftClient.getInstance();
    private final HunterSettings settings;
    private final Consumer<String> traceSink;
    private final Consumer<String> log;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterChunkIntake chunks;
    private final HunterSignalIntake signals;
    private final HunterAnalysis analysis;
    private final HunterPresence presence;
    private final HunterEvaluation evaluation;
    private final HunterDisplay display;
    private final HunterPathBlockage blockage;
    private final HunterCheckRegistry checks;
    private final HunterFallbackReader fallbacks;
    private final HunterFoundWatch found;
    private final HunterRepeatedLines repeated = new HunterRepeatedLines(System::currentTimeMillis);
    private final HunterLogRouter router;
    private boolean closed;
    private boolean mapShown;

    public HunterRuntime(HunterSettings settings, Consumer<String> sink, Consumer<String> announce) {
        this.settings = settings;
        traceSink = sink;
        router = new HunterLogRouter(sink, line -> HunterTraceFiles.shared().offer(line), HunterDiagnostics::on);
        this.log = line -> {
            HunterRepeatedLines.Verdict verdict = repeated.admit(line);
            summaries(verdict.summaries());
            if (verdict.write()) router.write(line);
            HunterJournal.get().add(line);
            HunterLogBuffer.get().add(line, this::mcpDimension);
        };
        world = new HunterWorldSession(client);
        regions = new HunterRegionMemory(client, settings, log, world);
        analysis = new HunterAnalysis(settings, log, world, regions);
        presence = new HunterPresence(client, settings);
        signals = new HunterSignalIntake(client, settings, log, world, regions);
        evaluation = new HunterEvaluation(client, settings, log, announce, world, regions);
        chunks = new HunterChunkIntake(client, settings, log, world, regions, signals, analysis, () -> closed, this::bind,
            (id, pos) -> checks().readFrame(world.dimension(), id, pos, true));
        blockage = new HunterPathBlockage(log);
        display = new HunterDisplay(settings, log, world, regions, chunks, signals, evaluation);
        fallbacks = new HunterFallbackReader(regions, (dim, portal) -> checks().rememberPortal(dim, portal),
            pin -> display.pin(pin.name(), pin.dimension(), pin.x(), pin.z()), this::log, settings, new WorldReader(client));
        checks = new HunterCheckRegistry(world, regions, fallbacks, this::log);
        found = new HunterFoundWatch(settings, world, regions, this::log, announce,
            site -> display.pin(site.waypoint(), site.dimension(), (int) Math.round(site.x()), (int) Math.round(site.z())));
        signals.fresh(found::notice);
        signals.ownBlocks(found::ignores);
    }

    public void start() {
        HunterMcpBridge.observe(this);
        HunterJournal.get().begin();
        bind();
        MeteorClient.EVENT_BUS.subscribe(chunks.source());
        MeteorClient.EVENT_BUS.subscribe(display);
        MeteorClient.EVENT_BUS.subscribe(blockage);
        MeteorClient.EVENT_BUS.subscribe(signals.source());
        log.accept("HunterBot mode=" + (settings.autopilot() ? "PILOT" : "SHADOW") + "; thresholds marked M are estimates");
    }

    private boolean bind() {
        HunterWorldSession.Binding binding = world.bind();
        if (binding.state() != HunterWorldSession.State.UNCHANGED) HunterJournal.get().activity(HunterActivity.WAITING);
        if (binding.state() == HunterWorldSession.State.UNAVAILABLE) {
            chunks.clear();
            signals.clear();
            chunks.clearArrivals();
            analysis.clearTrace();
            world.apply(binding);
            return false;
        }
        if (binding.state() == HunterWorldSession.State.UNSUPPORTED) {
            chunks.clear();
            signals.clear();
            world.apply(binding);
            return false;
        }
        if (binding.state() == HunterWorldSession.State.CHANGED) {
            HunterAtlasMaps.end(binding.previousServer());
            HunterMapOrders.serverChanged(binding.previousServer(), binding.server());
            regions.finishPrevious(binding.previousServer(), binding.server());
            world.apply(binding);
            chunks.clearArrivals();
            analysis.clearTrace();
            if (binding.connectionChanged()) presence.reset();
            analysis.clearWindows();
            chunks.clearWaiting();
            signals.clearWaiting();
            chunks.move(client.player.getChunkPos().x, client.player.getChunkPos().z);
            chunks.bootstrap();
            signals.bind();
        }
        return true;
    }

    @Override
    public void prioritizeTrailEnd(long tip) { analysis.prioritize(tip); }

    public void tick(long tick) {
        if (closed) return;
        regions.load();
        boolean available = bind();
        HunterTickClock.stage("runtime-bind");
        if (available && !mapShown) {
            HunterMinimapHud.show();
            mapShown = true;
        }
        if (available && regions.memory() != null) {
            int x = client.player.getChunkPos().x;
            int z = client.player.getChunkPos().z;
            regions.tick(x, z);
            chunks.move(x, z);
            chunks.poll();
            HunterTickClock.stage("regions-chunks");
            java.util.Set<Long> loaded = new java.util.HashSet<>();
            int radius = client.options.getClampedViewDistance() + 2;
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                if (client.world.getChunkManager().isChunkLoaded(x + dx, z + dz)) loaded.add(HunterCell.key(x + dx, z + dz));
            }
            regions.grid().publishLoaded(loaded);
            HunterTickClock.stage("loaded-chunks");
            signals.poll();
            chunks.drain();
            signals.drain();
            chunks.mergeWaiting();
            signals.mergeWaiting();
            HunterTickClock.stage("intake");
            fallbacks.tick(world.dimension(), world.session());
            analysis.trace(x, z);
            HunterTickClock.stage("fallbacks-trace");
            display.atlas(tick);
            HunterTickClock.stage("atlas");
            presence.scan();
            HunterTickClock.stage("presence");
        }
        analysis.finish();
        analysis.submitIfDue(tick);
        HunterTickClock.stage("analysis");
        if (available && regions.memory() != null) found.tick(tick, client.player.getX(), client.player.getZ());
        if (available && regions.memory() != null && evaluation.due(tick)) {
            evaluation.evaluate(tick);
            display.syncWaypoints();
        }
        HunterTickClock.stage("evaluation");
        regions.saveIfDue(tick);
        HunterTickClock.stage("save");
        if (available && regions.memory() != null) display.metricsIfDue(tick);
        if (available && regions.grid() != null) {
            String slow = regions.grid().measurements().flushTick(System.currentTimeMillis());
            if (slow != null) log(slow);
        }
        display.infoIfDue(tick);
        HunterTickClock.stage("metrics-info");
    }

    @Override
    public long nearbyPlayerMillisLeft(long now) { return presence.millisLeft(now); }

    public String status() { return (settings.autopilot() ? "pilot: " : "shadow: ") + evaluation.latest(); }
    public void log(String message) { log.accept("HunterBot " + message); }
    public void trace(String message) { router.write("HunterBot " + message); }

    public void flushRepeated() { summaries(repeated.flush()); }

    private void summaries(List<String> lines) {
        for (String summary : lines) {
            router.write(summary);
            HunterJournal.get().add(summary);
            HunterLogBuffer.get().add(summary, this::mcpDimension);
        }
    }
    public HunterWorldSession world() { return world; }
    private String mcpDimension() { return com.hunterbuddy.mcp.game.McpDimension.key(world == null || world.dimension() == null ? null : world.dimension().key()); }
    @Override public com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaColumns lavaColumns() { return chunks.lavaColumns(); }
    public HunterRegionMemory regions() { return regions; }
    public HunterChunkIntake chunks() { return chunks; }
    public HunterSignalIntake signals() { return signals; }
    public HunterAnalysis analysis() { return analysis; }
    public HunterPresence presence() { return presence; }
    public HunterEvaluation evaluation() { return evaluation; }
    public HunterDisplay display() { return display; }
    @Override public HunterPathBlockage blockage() { return blockage; }
    public HunterCheckRegistry checks() { return checks; }
    public HunterFoundWatch found() { return found; }

    @Override
    public void close() {
        flushRepeated();
        HunterMcpBridge.release(this);
        if (closed) return;
        closed = true;
        HunterMapVeil.instance().offline();
        HunterJournal.get().end();
        MeteorClient.EVENT_BUS.unsubscribe(chunks.source());
        MeteorClient.EVENT_BUS.unsubscribe(display);
        MeteorClient.EVENT_BUS.unsubscribe(blockage);
        MeteorClient.EVENT_BUS.unsubscribe(signals.source());
        signals.close();
        chunks.close();
        analysis.close();
        found.flush();
        display.retirePlan(world.server());
        HunterAtlasMaps.end(world.server());
        HunterMapOrders.closed(world.server());
        regions.close();
    }
}
