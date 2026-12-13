package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.memory.session.HunterPilotState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteReset;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterOwnPassages;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class HunterFoundWatch {
    private final HunterSettings settings;
    private final boolean pilot;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final Consumer<String> log;
    private final Consumer<String> announce;
    private final Consumer<HunterFoundSite> pin;
    private final HunterFoundDetector detector = new HunterFoundDetector();
    private final HunterOwnPassages passages = new HunterOwnPassages();
    private final List<HunterFoundSite> reported = new ArrayList<>();
    private Supplier<HunterSegment> trail = () -> null;
    private BooleanSupplier ready = () -> true;
    private Predicate<HunterSignal> ignored = signal -> false;
    private String server = "";
    private CompletableFuture<HunterPilotState> loading;
    private CompletableFuture<Void> saving;
    private HunterPilotState restored;
    private HunterPilotState attempted;
    private HunterFoundSite latest;
    private long lastTick = -20;
    private final HunterFoundMeasures measures = new HunterFoundMeasures();
    private final HunterFoundDistances distances = new HunterFoundDistances();
    private final Queue<HunterSignal> fresh = new ConcurrentLinkedQueue<>();
    private final java.util.Map<String, String> seeds = new java.util.concurrent.ConcurrentHashMap<>();
    private double playerX;
    private double playerZ;
    private long savedAt;

    public HunterFoundWatch(HunterSettings settings, HunterWorldSession world, HunterRegionMemory regions,
                            Consumer<String> log, Consumer<String> announce, Consumer<HunterFoundSite> pin) {
        this.settings = settings;
        pilot = settings.autopilot();
        this.world = world;
        this.regions = regions;
        this.log = log;
        this.announce = announce;
        this.pin = pin;
    }

    public void follow(Supplier<HunterSegment> value, BooleanSupplier restored) { trail = value; ready = restored; }
    public void notice(HunterSignal signal) { fresh.add(signal); }
    public String seed(HunterFoundSite site) { return seeds.getOrDefault(site.waypoint(), ""); }
    public void ignore(Predicate<HunterSignal> value) { ignored = value; }
    public boolean ignores(HunterSignal signal) { return ignored.test(signal); }
    public HunterFoundSite latest() { return latest; }
    public List<HunterFoundSite> reported() { return List.copyOf(reported); }

    public HunterFoundMeasure measure(HunterFoundSite site, HunterGrid grid) {
        return measures.of(site).orElseGet(() -> HunterFoundMeasure.recalculated(site, settings, grid, distances));
    }

    public void endRun() { measures.clear(); }

    void keepMeasure(HunterFoundSite site, HunterFoundMeasure measure) { measures.keep(site, measure); }

    public CompletableFuture<HunterPilotState> loading() {
        if (!server.equals(world.server()) || loading == null) {
            flush();
            server = world.server();
            reported.clear();
            measures.clear();
            latest = null;
            restored = null;
            attempted = null;
            saving = null;
            lastTick = -20;
            loading = HunterRouteReset.beforePilotStateLoad(world.server()).thenCompose(ignored -> regions.loadPilotState());
        }
        return loading;
    }

    public void restore(List<HunterFoundSite> sites) {
        for (HunterFoundSite site : sites) if (!known(site)) reported.add(site);
    }

    public void tick(long tick, double x, double z) {
        CompletableFuture<HunterPilotState> pending = loading();
        if (!pending.isDone()) return;
        if (restored == null) {
            restored = pending.join();
            HunterMapSelection.restore(server, restored.mapSelection());
            HunterMapOrders.restore(server, restored.mapOrders());
            if (!pilot && restored.area() != null && !HunterMapOrders.areaCancelQueued(server)) HunterMapOrders.showArea(server, restored.area());
            restore(restored.reportedSites());
        }
        saveShadow(tick);
        if (!ready.getAsBoolean()) return;
        playerX = x;
        playerZ = z;
        HunterGrid grid = regions.grid();
        if (grid != null) for (HunterSignal signal = fresh.poll(); signal != null; signal = fresh.poll()) judge(grid, signal.x() + .5, signal.z() + .5, "signal", tick);
        if (tick - lastTick < 20) return;
        lastTick = tick;
        if (grid != null) judge(grid, x, z, "player", tick);
    }

    private void judge(HunterGrid grid, double centerX, double centerZ, String seed, long tick) {
        HunterSegment segment = trail.get();
        int[] constructionChunks = {HunterFoundMeasure.UNMEASURED};
        HunterFoundSite found = detector.detect(world.dimension(), grid, centerX, centerZ, System.currentTimeMillis(), segment, settings,
            signal -> ignored.test(signal) || passages.near(world.dimension(), signal, regions.memory().server(world.server()), restored.crossings()),
            chunks -> constructionChunks[0] = chunks);
        if (found == null || known(found)) return;
        seeds.put(found.waypoint(), seed);
        String message = "FOUND kind=" + found.kind() + " dim=" + found.dimension() + " center=" + found.center()
            + " evidence=" + found.evidenceText() + " branch=" + (segment == null ? "none" : segment.id())
            + " seed=" + seed + " distance=" + Math.round(Math.hypot(found.x() - playerX, found.z() - playerZ));
        log.accept(message);
        announce.accept("HunterBot " + message);
        HunterFoundMeasure measure = HunterFoundMeasure.detected(found, settings, grid, constructionChunks[0], distances);
        keepMeasure(found, measure);
        log.accept(measure.line(found));
        pin.accept(found);
        reported.add(found);
        latest = found;
        saveShadow(tick);
    }

    private boolean known(HunterFoundSite found) {
        return reported.stream().anyMatch(site -> site.dimension() == found.dimension() && Math.hypot(site.x() - found.x(), site.z() - found.z()) < 128);
    }

    private HunterPilotState snapshot() {
        return new HunterPilotState(restored.version(), restored.attempts(), restored.deferrals(), restored.branches(), reported(), restored.skips(),
            restored.crossings(), restored.regearReset(), restored.endCandidate(), restored.ends(), restored.learning(), restored.search(),
            restored.userPortals(), restored.exits(), restored.selection(), restored.line(), restored.exams(), restored.kept(), HunterMapSelection.snapshot(server),
            HunterMapOrders.snapshot(server), HunterMapOrders.areaCancelQueued(server) ? null : restored.area(), restored.inspectedExits());
    }

    private void saveShadow(long tick) {
        if (pilot || restored == null) return;
        if (saving != null) {
            if (!saving.isDone()) return;
            try { saving.join(); }
            catch (RuntimeException ex) { log.accept("FOUND_STATE_SAVE_FAILED reason=" + ex.getMessage()); attempted = null; }
            saving = null;
        }
        HunterPilotState snapshot = snapshot();
        if (snapshot.equals(attempted) && tick - savedAt < 600) return;
        attempted = snapshot;
        savedAt = tick;
        saving = regions.savePilotState(server, snapshot);
    }

    public void flush() {
        if (pilot || restored == null || server.isEmpty()) return;
        HunterPilotState snapshot = snapshot();
        regions.savePilotState(server, snapshot).exceptionally(ex -> {
            log.accept("FOUND_STATE_SAVE_FAILED reason=" + ex.getMessage());
            return null;
        });
    }
}
