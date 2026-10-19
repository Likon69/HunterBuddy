package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.math.BlockPos;

public final class HunterRoute {
    public enum Phase { FOLLOW, GAP, SEARCH, SELECT, TRANSIT, RECOVER, RETURN }
    final HunterRuntime runtime;
    final HunterSettings settings;
    final WorldReader world;
    final BaritoneBridge baritone;
    final Outputs outputs;
    final HunterNavigation navigation = new HunterNavigation();
    final HunterHighways highways = new HunterHighways();
    final BlockPos home;
    final String homeWorld;
    final HunterDimension dimension;
    final HunterPassage passage;
    final HunterFlightDistance flightDistance = new HunterFlightDistance();
    final Map<String, Integer> attempts = new HashMap<>();
    final Set<String> deferred = new HashSet<>();
    Phase phase = Phase.FOLLOW;
    HunterSegment segment;
    HunterFrontier next;
    BlockPos target;
    Long lastKnown;
    long gapOrigin;
    double heading;
    int gap;
    int searchIndex;
    int recoveries;
    long noOldSince = -1;
    long started = -1;
    long lastProgressChunk = Long.MIN_VALUE;
    String result = "no private old trail available";
    CompletableFuture<HunterFrontier> saved;
    private HunterTuning measuredTuning;
    private long savedReadAt = Long.MIN_VALUE;

    public HunterRoute(HunterRuntime runtime, HunterSettings settings, WorldReader world, BaritoneBridge baritone, Outputs outputs, HunterPassage passage) {
        this.runtime = runtime;
        this.settings = settings;
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        this.passage = passage;
        home = world.feet().toImmutable();
        homeWorld = world.storageKey();
        dimension = HunterDimension.from(world.identity().dimensionKey());
    }

    int vd() { HunterGrid grid = runtime.regions().grid(); return grid == null || grid.measuredVd == 0 ? 4 : grid.measuredVd; }
    int x() { return world.feet().getX() >> 4; }
    int z() { return world.feet().getZ() >> 4; }
    long position() { return HunterCell.key(x(), z()); }
    HunterTuning tuning() {
        if (measuredTuning == null) measuredTuning = settings.tuning();
        return measuredTuning;
    }
    double distance(long key) { return Math.hypot(HunterCell.x(key) - x(), HunterCell.z(key) - z()); }

    void select(HunterSegment chosen, double direction) {
        segment = chosen;
        heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(this::distance)).orElseThrow();
        gap = 0;
        phase = Phase.FOLLOW;
        runtime.log("FOLLOW segment=" + segment.id() + " heading=" + heading + " vd=" + vd());
    }

    void aim(long key, TickContext ctx) {
        BlockPos destination = navigation.point(key, home.getY());
        if (navigation.publicLeg(dimension, world.feet(), destination, tuning())) {
            result = "public highway leg refused";
            phase = Phase.SELECT;
            target = null;
            runtime.log("PUBLIC_LEG_REFUSED target=" + destination.toShortString());
            return;
        }
        target = destination;
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, "hunter " + phase + " " + target.toShortString());
    }

    HunterFrontier best() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return null;
        return grid.frontier.values().stream().filter(branch -> !deferred.contains(branch.id()))
            .filter(branch -> attempts.getOrDefault(branch.id(), 0) < settings.integer("branch-attempts"))
            .filter(branch -> highways.distance(dimension, branch.target()) > tuning().highwayTolerance())
            .filter(branch -> {
                HunterSegment candidate = grid.segments.get(branch.segment());
                return candidate == null || !grid.traversed.contains(candidate.id()) && !highways.follows(dimension, candidate, tuning());
            })
            .max(Comparator.comparingDouble(branch -> branch.priority() / (1 + distance(branch.target())))).orElse(null);
    }

    boolean frontierReady() {
        next = best();
        if (next != null) return true;
        if (saved == null) {
            long now = System.nanoTime() / 1_000_000;
            if (savedReadAt != Long.MIN_VALUE && now - savedReadAt < settings.integer("frontier-read-seconds") * 1000L) return false;
            Set<String> excluded = new HashSet<>(deferred);
            attempts.forEach((id, visits) -> { if (visits >= settings.integer("branch-attempts")) excluded.add(id); });
            HunterGrid grid = runtime.regions().grid();
            if (grid != null) for (String id : grid.traversed) { excluded.add(id + ":A"); excluded.add(id + ":B"); }
            saved = runtime.regions().savedFrontier(world.feet().getX(), world.feet().getZ(), excluded);
            savedReadAt = now;
            return false;
        }
        if (!saved.isDone()) return false;
        try { next = saved.join(); }
        catch (RuntimeException ex) { runtime.log("FRONTIER_READ_FAILED reason=" + ex.getMessage()); }
        return true;
    }

    void retryFrontierRead() {
        if (saved != null && saved.isDone() && System.nanoTime() / 1_000_000 - savedReadAt
            >= settings.integer("frontier-read-seconds") * 1000L) saved = null;
    }

    void endBranch(String reason, boolean confirmed) {
        HunterGrid grid = runtime.regions().grid();
        if (confirmed && lastKnown != null && grid != null && highways.distance(dimension, lastKnown) > tuning().highwayTolerance()) {
            HunterNode end = new HunterNode(dimension, HunterCell.x(lastKnown), HunterCell.z(lastKnown), HunterNode.Kind.END,
                HunterNode.Square.NONE, 0, ChunkEra.OLD_112, segment == null ? List.of() : List.of(segment.id()), System.currentTimeMillis());
            grid.putNode(end);
        }
        if (confirmed && segment != null && grid != null) {
            grid.traversed.add(segment.id());
            grid.removeFrontier(segment.id() + ":A");
            grid.removeFrontier(segment.id() + ":B");
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
            runtime.regions().complete(segment);
        }
        if (!confirmed && segment != null) {
            deferred.add(segment.id() + ":A");
            deferred.add(segment.id() + ":B");
        }
        runtime.log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason);
        phase = Phase.SELECT;
        saved = null;
        next = null;
    }

    void returnHome(String reason) {
        if (phase == Phase.RETURN) return;
        result = reason;
        phase = Phase.RETURN;
        runtime.log("RETURN reason=" + reason);
    }

    void observe(TickContext ctx, FlightPlan plan, HunterRouteBrain brain) {
        measuredTuning = settings.tuning();
        if (started < 0) started = ctx.tick();
        if (runtime.world().dimension() != dimension && !passage.checking()) returnHome("dimension changed");
        if (ctx.tick() - started >= settings.integer("mission-minutes") * 1200L) returnHome("mission time limit reached");
        HunterGrid grid = runtime.regions().grid();
        if (grid != null && phase != Phase.RETURN && phase != Phase.RECOVER && phase != Phase.TRANSIT && phase != Phase.SELECT) {
            int radius = world.client().options.getClampedViewDistance();
            if (navigation.oldInView(grid, x(), z(), radius)) noOldSince = -1;
            else if (noOldSince < 0) noOldSince = ctx.tick();
            else if (ctx.tick() - noOldSince >= settings.integer("lost-seconds") * 20L) {
                if (lastKnown == null || recoveries++ >= settings.integer("branch-attempts")) {
                    endBranch("old trail lost; branch recovery limit reached", false);
                    recoveries = 0;
                }
                else { phase = Phase.RECOVER; runtime.log("TRACE_LOST returnTo=" + lastKnown); }
            }
        }
        if (plan.returning) {
            phase = Phase.RETURN;
        } else {
            brain.execute(ctx);
            if (phase == Phase.RETURN) {
                brain.execute(ctx);
                plan.beginReturn(ctx);
            }
            else if (target != null && !target.equals(plan.destination)) {
                plan.destination = target;
                plan.landing = null;
                plan.bestDistance = Double.POSITIVE_INFINITY;
                plan.improvedAt = ctx.tick();
            }
        }
        runtime.display().pilotLines(List.of("Stage=" + phase + " segment=" + (segment == null ? "none" : segment.id()),
            "Target=" + (target == null ? "none" : target.toShortString()) + " gap=" + gap,
            "Next frontier=" + (next == null ? "none" : next.id())));
        long key = position();
        if (key != lastProgressChunk) {
            lastProgressChunk = key;
            ctx.progress("hunter route " + phase + " chunk=" + x() + "," + z());
        }
    }
}
