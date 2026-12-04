package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingOrigin;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalExclusion;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterHubProximity;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterSquareProjection;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.function.Supplier;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public final class HunterSkipMemory {
    private final HunterBranchRun branch;
    private final HunterBranchChoice choice;
    private final HunterPassageZones passageZones;
    private final HunterCrossingHold hold;
    private final HunterExitRegistry exits;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterPlayerView player;
    private final HunterRunState runState;
    private final HunterCrossingLearning crossingLearning;
    private final HunterUserPortals userPortals;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;
    private final WorldReader world;

    private final Set<String> failedPortals = new HashSet<>();
    private final List<HunterNode> skips = new ArrayList<>();

    private static final long VALUE_REFRESH_TICKS = 20;
    private final HunterCrossingActivity activity;
    private final HunterSquareProjection projection = new HunterSquareProjection();
    private final HunterHubProximity hubs = new HunterHubProximity();
    private final HunterPortalExclusion exclusion = new HunterPortalExclusion();
    private final HunterCandidates candidates;
    private final HunterEndRetention ends;
    private final HunterMotifRetention motifs;
    private final Set<String> unknownPaths = new HashSet<>();
    private final Map<String, String> decided = new HashMap<>();
    private final Map<String, HunterCrossingEligibility.Verdict> zoned = new HashMap<>();
    private final HunterCrossingEligibility eligibility;
    private final Map<String, List<String>> classified = new HashMap<>();
    private long valuesAt = -VALUE_REFRESH_TICKS;
    private boolean postponed;
    private boolean retentionSkipped;
    private final Set<String> notRetained = new HashSet<>();
    private final Map<Long, Integer> approachFailures = new HashMap<>();

    public void retain(long since) {
        HunterGrid grid = runtime.regions().grid();
        if (!branch.following()) {
            if (!retentionSkipped) runtime.log("SKIP_RETAIN_SKIPPED reason=not-following");
            retentionSkipped = true;
            return;
        }
        retentionSkipped = false;
        if (grid == null) return;
        retainTopology(grid, since);
        retainSeenPortals(grid);
        motifs.retain(grid);
        refreshValuesNow();
    }

    private void retainTopology(HunterGrid grid, long since) {
        for (HunterNode node : grid.nodes().values().stream().toList()) {
            if (node.dimension() != session.dimension() || node.kind() != HunterNode.Kind.SQUARE && node.kind() != HunterNode.Kind.STOP) continue;
            if (node.user()) continue;
            if (node.seenAt() < since) { noteNotRetained(node, "seenAt-before-since", since); continue; }
            if (node.square() == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) { noteNotRetained(node, "seen-portal-unusable", since); continue; }
            if (node.skip() != null) { synchronize(node); continue; }
            if (oppositeCrossing(node)) {
                noteNotRetained(node, "opposite-crossing", since);
                node.noteSkip(HunterNode.Skip.EXPLORED);
                synchronize(node);
                grid.touch(node.chunkX(), node.chunkZ());
                continue;
            }
            if (navigation.highways().distance(node.dimension(), node.x(), node.z()) <= navigation.tuning().highwayTolerance()) {
                noteNotRetained(node, "highway", since); continue; }
            if (nearHub(grid, node)) { noteNotRetained(node, "near-hub", since); continue; }
            if (retained(node) == null) {
                skips.add(node.snapshot());
                runtime.log("SKIP_RETAINED kind=" + node.kind() + " node=" + node.id() + " dim=" + node.dimension() + " side=" + node.side());
            } else synchronize(node);
        }
    }

    private void noteNotRetained(HunterNode node, String reason, long since) {
        if (node.skip() != null || retained(node) != null || !notRetained.add(node.id())) return;
        runtime.log("SKIP_NOT_RETAINED kind=" + node.kind() + " node=" + node.id() + " reason=" + reason
            + (reason.equals("seenAt-before-since") ? " ageMs=" + (since - node.seenAt()) : ""));
    }
    public long playerNearMillisLeft() { return runtime.nearbyPlayerMillisLeft(player.epochMs()); }

    public boolean crossingPostponed() {
        long left = playerNearMillisLeft();
        if (left > 0 && !postponed) runtime.log("CROSSING_POSTPONED reason=PLAYER_NEAR radius=" + settings.integer("player-radius") + " ms_left=" + left);
        postponed = left > 0;
        return postponed;
    }

    private void refreshValuesWhenStale() {
        if (runState.clockTick() - valuesAt >= VALUE_REFRESH_TICKS) refreshValuesNow();
    }

    private void refreshValuesNow() {
        valuesAt = runState.clockTick();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        for (HunterNode node : skips) {
            if (valued(node)) assess(node, cells);
        }
    }

    private boolean valued(HunterNode node) {
        return node.dimension() == session.dimension() && node.skip() == null && !node.late() && !always(node) && node.kind() != HunterNode.Kind.END && eligible(node);
    }

    boolean eligible(HunterNode node) {
        HunterCrossingEligibility.Verdict verdict = eligibility.of(node);
        if (!verdict.equals(zoned.put(identity(node), verdict))) runtime.log("CROSSING_ZONE node=" + node.id() + " zone=" + verdict.mode()
            + " eligible=" + verdict.eligible() + " reason=" + verdict.reason());
        return verdict.eligible();
    }

    private static boolean always(HunterNode node) {
        return node.kind() == HunterNode.Kind.END && node.confirmedEnd() || node.square() == HunterNode.Square.SEEN_PORTAL
            || node.square() == HunterNode.Square.OWN_PORTAL || node.user();
    }

    private void assess(HunterNode node, Long2ByteMap cells) {
        double detour = detourChunks(node, cells);
        if (Double.isNaN(detour)) {
            node.recordDecision(HunterCrossingValue.OBSERVE);
            return;
        }
        boolean pathUnknown = Double.isInfinite(detour);
        if (pathUnknown) detour = navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ()));
        HunterCandidate candidate = candidates.of(node, detour, player.epochMs());
        classified.put(identity(node), candidate.classes());
        HunterVerdict verdict = crossingLearning.crossingValue().evaluate(candidate, crossingLearning.knowledge().learning(),
            crossingLearning.knowledge().cost(), crossingLearning.knowledge().gain());
        node.noteCrossingDecision(verdict.cross() ? HunterCrossingValue.CROSS : HunterCrossingValue.OBSERVE, verdict.ratio());
        String line = verdict.describe(node.id());
        if (crossingLearning.crossingValue().weakOnly(candidate)) line += " reason=weak-only";
        if (pathUnknown) line += " detour=unknown cell=" + blockingCell(node);
        if (!line.equals(decided.put(identity(node), line))) runtime.log("SIGNAL_DECISION " + line);
    }

    private String blockingCell(HunterNode node) {
        HunterGrid grid = runtime.regions().grid(node.dimension());
        if (grid == null) return "unknown";
        if (!grid.wasReceived(HunterCell.key(node.chunkX(), node.chunkZ()))) return "not-received";
        if (navigation.era(grid, node.dimension(), node.chunkX(), node.chunkZ()) == ChunkEra.UNSEEN) return "received-unclassified";
        if (!navigation.allowed(grid, node.dimension(), node.chunkX(), node.chunkZ())) return "excluded:not-near-trail";
        return "unknown";
    }

    public List<String> classesOf(HunterNode node) {
        List<String> known = classified.get(identity(node));
        return known != null ? known : candidates.of(node, 0, player.epochMs()).classes();
    }

    static String identity(HunterNode node) { return node.dimension() + ":" + node.id(); }

    private double detourChunks(HunterNode node, Long2ByteMap cells) {
        return ahead(node) ? 0 : travelDistance(node, cells);
    }

    boolean ahead(HunterNode node) {
        double dx = node.x() - player.x();
        double dz = node.z() - player.z();
        return dx * Math.cos(branch.heading()) + dz * Math.sin(branch.heading()) >= 0;
    }

    public HunterNode portalNear(long cell) {
        return skips.stream().filter(node -> node.dimension() == session.dimension() && node.square() == HunterNode.Square.SEEN_PORTAL && node.skip() == null)
            .filter(this::usableSeenNode)
            .filter(node -> Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)) <= navigation.vd())
            .min(Comparator.comparingDouble((HunterNode node) -> Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)))
                .thenComparing(node -> node.id())).orElse(null);
    }

    private void retainSeenPortals(HunterGrid grid) {
        new HunterPortalFrames(world, runtime::log, userPortals).refresh(grid);
        for (HunterPortal portal : userPortals.crossable(session.dimension(), grid.portals().values())) {
            if (grid.portalReadings().shape(portal.id()) == null) continue;
            if (failedPortals.contains(HunterPortalGeometry.portalKey(session.dimension(), portal))) continue;
            int x = (int) Math.floor(portal.x() / 16);
            int z = (int) Math.floor(portal.z() / 16);
            if (navigation.highways().distance(session.dimension(), portal.x(), portal.z()) <= navigation.tuning().highwayTolerance()) continue;
            HunterNode node = new HunterNode(session.dimension(), x, z, HunterNode.Kind.STOP, HunterNode.Square.SEEN_PORTAL, 0,
                navigation.era(grid, session.dimension(), x, z), List.of(), player.epochMs()).withPortalFrame(portal.id());
            migrateSeenNodes(grid, node, portal);
            passageZones.openPortalCorridor(node);
            if (retained(node) != null) continue;
            HunterNode stored = grid.nodes().getOrDefault(node.id(), node);
            stored.noteInspected(true);
            if (oppositeCrossing(stored)) stored.noteSkip(HunterNode.Skip.EXPLORED);
            if (stored == node) grid.putNode(stored);
            grid.touch(x, z);
            skips.add(stored.snapshot());
            runtime.log("SKIP_RETAINED kind=" + stored.kind() + " node=" + stored.id() + " dim=" + stored.dimension() + " portal=" + portal.id());
        }
    }

    public boolean retainEnd(long cell, ChunkEra era, List<String> segments, boolean late, String endReason) {
        return ends.retain(cell, era, segments, late, endReason);
    }

    private void migrateSeenNodes(HunterGrid grid, HunterNode node, HunterPortal portal) {
        var legacy = Stream.concat(grid.nodes().values().stream(), skips.stream())
            .filter(known -> known.dimension() == node.dimension() && known.square() == HunterNode.Square.SEEN_PORTAL
                && HunterPortalGeometry.legacyFrame(known) && HunterPortalGeometry.matchesFrame(known, portal,
                    grid.portalReadings().shape(portal.id()))).distinct().toList();
        for (HunterNode known : legacy) {
            node.migrateObservedStatus(known);
            grid.removeNode(known.id(), false);
            skips.removeIf(retained -> retained.dimension() == known.dimension() && retained.id().equals(known.id()));
        }
        HunterNode stored = grid.nodes().get(node.id());
        if (stored != null && node.skip() != null) stored.noteSkip(node.skip());
        HunterNode retained = retained(node);
        if (retained != null && node.skip() != null) retained.noteSkip(node.skip());
    }

    public void confirmEnd(long cell, boolean lost) { ends.confirm(cell, lost); }

    private String forcedKey;
    private String farPortalLoggedFor;

    private boolean forced(HunterNode node) { return forcedKey != null && key(node).equals(forcedKey); }
    public void force(HunterNode node) { forcedKey = node == null ? null : key(node); }

    public boolean orderedUserDueNow() {
        if (forcedKey == null) return false;
        HunterNode node = skips.stream().filter(candidate -> candidate.user() && forced(candidate)).findFirst().orElse(null);
        if (node == null) return false;
        synchronizeStatuses();
        return dueNowReason(node) == null && knownPath(node, new Long2ByteOpenHashMap());
    }

    public String refusal(HunterNode node) {
        HunterCrossingEligibility.Verdict verdict = eligibility.of(node);
        if (!verdict.eligible()) return verdict.reason();
        if (node.square() == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return "seen-portal-unusable";
        return knownPath(node, new Long2ByteOpenHashMap()) ? null : "no-known-path";
    }

    public boolean awaitingPath(HunterNode node) {
        if (!eligibility.of(node).eligible()) return false;
        if (node.square() == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return false;
        boolean pending = Double.isNaN(travelDistance(node, new Long2ByteOpenHashMap()));
        if (pending) choice.markFieldPending();
        return pending;
    }

    public HunterNode best() {
        synchronizeStatuses();
        if (hold.crossingRefused()) return null;
        HunterNode forced = forcedKey == null ? null : skips.stream().filter(known -> key(known).equals(forcedKey)).findFirst().orElse(null);
        if (forced != null && forced.skip() == null && forced.dimension() == session.dimension()) return forced;
        refreshValuesWhenStale();
        HunterNode end = skips.stream().filter(node -> node.dimension() == session.dimension() && node.skip() == null && !node.late() && node.confirmedEnd()
            && key(node).equals(runState.endCandidate()) && eligible(node)).findFirst().orElse(null);
        if (end != null) return end;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return skips.stream().filter(node -> {
            return node.dimension() == session.dimension() && node.skip() == null && !node.late() && crossable(node) && knownPath(node, cells);
        })
            .min(preference(cells)).orElse(null);
    }

    public boolean candidateBeatsReturn(HunterCrossing open) { return beatsReturn(open, best()); }

    public boolean lateEndBeatsReturn(HunterCrossing open) { return beatsReturn(open, lateBest()); }

    public boolean lateEndHoldsReturn(HunterCrossing open) { return open != null && holdsReturn(open.origin(), lateEndBeatsReturn(open)); }

    private boolean beatsReturn(HunterCrossing open, HunterNode candidate) {
        if (candidate == null) return false;
        if (open == null) return true;
        double chunks = navigation.distance(HunterCell.key(candidate.chunkX(), candidate.chunkZ()));
        int limit = settings.integer("crossing-now-chunks");
        boolean beats = beats(open.origin(), chunks, limit);
        if (!beats && !open.id().equals(farPortalLoggedFor)) {
            farPortalLoggedFor = open.id();
            runtime.log("RETURN_OVER_FAR_PORTAL portal=" + candidate.id() + " chunks=" + Math.round(chunks) + " limit=" + limit);
        }
        return beats;
    }

    static boolean holdsReturn(HunterCrossingOrigin origin, boolean lateEndWins) { return origin == HunterCrossingOrigin.USER_ORDER && lateEndWins; }

    static boolean beats(HunterCrossingOrigin origin, double chunks, int limit) { return origin != HunterCrossingOrigin.USER_ORDER || chunks <= limit; }

    public HunterNode nowBest() {
        synchronizeStatuses();
        if (hold.crossingRefused()) { noteNotNow("crossing-refused"); return null; }
        refreshValuesWhenStale();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        activity.beginSelection();
        HunterNode next = skips.stream().filter(this::dueNow).filter(node -> knownNowPath(node, cells))
            .min(Comparator.comparing((HunterNode node) -> !forced(node)).thenComparing(preference(cells))).orElse(null);
        activity.finishSelection(next);
        return next;
    }

    private boolean dueNow(HunterNode node) {
        String reason = dueNowReason(node);
        if (reason != null) activity.noteNotNow(node, reason, "unknown");
        return reason == null;
    }

    private String dueNowReason(HunterNode node) {
        if (node.square() == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return "seen-portal-unusable";
        boolean decided = node.square() == HunterNode.Square.SEEN_PORTAL || HunterCrossingValue.CROSS.equals(node.decision());
        if (node.dimension() != session.dimension()) return "dimension";
        if (node.skip() != null) return "finished";
        if (node.late()) return "late";
        if (node.kind() == HunterNode.Kind.END && !localConfirmedEnd(node)) return "end";
        if (!decided && !localConfirmedEnd(node)) return "decision";
        if (!eligible(node)) return "ineligible";
        if (!forced(node) && navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())) > settings.integer("crossing-now-chunks")) return "distance";
        return null;
    }

    static boolean localConfirmedEnd(HunterNode node) {
        return node.kind() == HunterNode.Kind.END && node.confirmedEnd() && !node.lostEnd() && node.dimension() == HunterDimension.NETHER;
    }

    private boolean knownNowPath(HunterNode node, Long2ByteMap cells) {
        boolean known = knownPath(node, cells);
        if (!known) {
            activity.noteBlocked(node);
            activity.noteNotNow(node, "known-path", "false");
        }
        else activity.noteKnownPath(node);
        return known;
    }

    private Comparator<HunterNode> preference(Long2ByteMap cells) {
        return Comparator.comparingInt(HunterSkipMemory::crossingClass)
            .thenComparingInt(this::approachFailures)
            .thenComparing(Comparator.comparingDouble((HunterNode node) -> node.evaluation().crossingRatio()).reversed())
            .thenComparingDouble(node -> travelDistance(node, cells))
            .thenComparing(node -> node.id());
    }

    public boolean crossable(HunterNode node) {
        if (node.kind() == HunterNode.Kind.END && !node.confirmedEnd() || !eligible(node)) return false;
        if (node.square() == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return false;
        return always(node) || HunterCrossingValue.CROSS.equals(node.decision());
    }

    boolean usableSeenNode(HunterNode node) {
        if (HunterPortalGeometry.legacyFrame(node)) return false;
        HunterGrid grid = runtime.regions().grid(node.dimension());
        return grid != null && userPortals.crossable(node.dimension(), grid.portals().values()).stream()
            .anyMatch(portal -> (int) Math.floor(portal.x() / 16) == node.chunkX() && (int) Math.floor(portal.z() / 16) == node.chunkZ()
                && HunterPortalGeometry.matchesFrame(node, portal, grid.portalReadings().shape(portal.id()))
                && !failedPortals.contains(HunterPortalGeometry.portalKey(node.dimension(), portal)));
    }

    public HunterNode lateBest() {
        synchronizeStatuses();
        if (hold.crossingRefused()) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return skips.stream().filter(node -> node.dimension() == session.dimension() && node.kind() == HunterNode.Kind.END && node.confirmedEnd()
                && node.skip() == null && node.late() && eligible(node) && knownPath(node, cells))
            .min(Comparator.<HunterNode>comparingInt(this::approachFailures)
                .thenComparingDouble((HunterNode node) -> travelDistance(node, cells))
                .thenComparing(node -> node.id())).orElse(null);
    }

    private void synchronizeStatuses() {
        for (HunterNode node : skips) {
            HunterGrid grid = runtime.regions().grid(node.dimension());
            HunterNode current = grid == null ? null : grid.nodes().get(node.id());
            if (current != null && takesStatusFromTheMap(node)) {
                node.synchronizeStatus(current);
            }
            if (node.skip() == null && !node.user() && oppositeCrossing(node)) {
                node.noteSkip(HunterNode.Skip.EXPLORED);
                if (current != null) { current.noteSkip(node.skip()); grid.touch(node.chunkX(), node.chunkZ()); }
            }
        }
        if (skips.stream().noneMatch(node -> node.skip() == null && !node.late() && key(node).equals(runState.endCandidate()))) runState.noteEndCandidate("");
    }

    static boolean needsKnownPath(HunterNode node) { return !node.user(); }

    private boolean knownPath(HunterNode node, Long2ByteMap cells) {
        if (!needsKnownPath(node)) return true;
        double length = travelDistance(node, cells);
        if (Double.isNaN(length)) { choice.markFieldPending(); return false; }
        if (Double.isFinite(length)) return true;
        if (unknownPaths.add(key(node))) runtime.log("SKIP_SKIPPED_UNKNOWN_PATH node=" + node.id() + " reason="
            + navigation.unreachableReason(HunterCell.key(node.chunkX(), node.chunkZ())));
        return false;
    }

    public double travelDistance(HunterNode node, Long2ByteMap cells) {
        return navigation.travelDistance(runtime.regions().grid(node.dimension()), player.feet().getX() / 16.0, player.feet().getZ() / 16.0,
            HunterCell.key(node.chunkX(), node.chunkZ()), cells);
    }

    public CompletableFuture<Void> mark(HunterNode node, HunterNode.Skip status) {
        if (status == HunterNode.Skip.FAILED && node.square() == HunterNode.Square.SEEN_PORTAL) return CompletableFuture.completedFuture(null);
        node.noteSkip(status);
        if (key(node).equals(runState.endCandidate())) runState.noteEndCandidate("");
        if (!takesStatusFromTheMap(node)) return CompletableFuture.completedFuture(null);
        synchronize(node);
        if (!runtime.regions().regionReady(node.dimension(), node.x(), node.z())) return null;
        HunterGrid grid = runtime.regions().grid(node.dimension());
        HunterNode current = grid.nodes().get(node.id());
        if (current == null) grid.putNode(node.snapshot());
        else { current.noteSkip(status); grid.touch(node.chunkX(), node.chunkZ()); }
        return runtime.regions().save(node.dimension(), HunterRegion.key(node.chunkX(), node.chunkZ()));
    }

    HunterNode retained(HunterNode node) {
        return skips.stream().filter(known -> known.dimension() == node.dimension() && known.id().equals(node.id())).findFirst().orElse(null);
    }

    static boolean takesStatusFromTheMap(HunterNode node) { return !node.user(); }

    private void synchronize(HunterNode node) {
        HunterNode known = retained(node);
        if (known == null) return;
        if (node.skip() != null && takesStatusFromTheMap(known)) known.noteSkip(node.skip());
        else if (known.skip() != null) node.noteSkip(known.skip());
        known.synchronizeScore(node);
    }

    boolean oppositeCrossing(HunterNode node) {
        HunterWindow window = node.kind() == HunterNode.Kind.SQUARE ? projection.project(node).window()
            : new HunterWindow((int) Math.floor(node.dimension().project(node.chunkX() * 16.0)) - 1,
                (int) Math.floor(node.dimension().project(node.chunkZ() * 16.0)) - 1,
                (int) Math.ceil(node.dimension().project((node.chunkX() + 1) * 16.0)),
                (int) Math.ceil(node.dimension().project((node.chunkZ() + 1) * 16.0)));
        return passageZones.crossingsStream().anyMatch(crossing ->
            crossing.from() == node.dimension().opposite() && window.contains(crossing.source().x(), crossing.source().z())
                || crossing.to() == node.dimension().opposite() && window.contains(crossing.destination().x(), crossing.destination().z()));
    }

    private static int crossingClass(HunterNode node) {
        if (node.kind() == HunterNode.Kind.END) return 0;
        if (node.square() == HunterNode.Square.SEEN_PORTAL) return 1;
        return node.square() == HunterNode.Square.OWN_PORTAL ? 2 : 3;
    }

    private String key(HunterNode node) { return node.dimension() + ":" + node.id(); }
    private boolean nearHub(HunterGrid grid, HunterNode node) { return hubs.near(grid, node, navigation.tuning().hubRadius()); }
    public boolean noteFailedPortal(String value) { return failedPortals.add(value); }
    public boolean portalFailed(Object value) { return failedPortals.contains(value); }
    public boolean retainSkip(HunterNode value) { return skips.add(value); }
    public void clearSkips() { skips.clear(); }
    public boolean removeSkips(java.util.function.Predicate<? super HunterNode> predicate) { return skips.removeIf(predicate); }
    public java.util.stream.Stream<HunterNode> skipsStream() { return skips.stream(); }
    public void noteNotNow(String reason) { activity.noteNotNow(reason, skips); }
    public HunterNode activityNext() { return activity.activityNext(); }
    public String activityWait() { return activity.activityWait(); }
    public String activityReason(HunterNode node) { return activity.activityReason(node); }
    public int approachFailures(HunterNode node) { return approachFailures.getOrDefault(HunterCell.key(node.chunkX(), node.chunkZ()), 0); }

    public Integer noteApproachFailure(Long key, Integer value, java.util.function.BiFunction<? super Integer, ? super Integer, ? extends Integer> merge) {
        return approachFailures.merge(key, value, merge); }

    private boolean overworldTrailExhausted() { return branch.frontierExhausted() && exits.open(HunterDimension.OVERWORLD).isEmpty(); }

    public HunterSkipMemory(HunterBranchRun branch, HunterBranchChoice choice, HunterPassageZones passageZones, HunterCrossingHold hold, HunterExitRegistry exits,
        HunterNavigation navigation, HunterRouteSession session, HunterPlayerView player, HunterRunState runState,
        HunterCrossingLearning crossingLearning, HunterUserPortals userPortals, HunterSettings settings, HunterRouteRuntime runtime,
        WorldReader world) {
        this.branch = branch; this.choice = choice; this.passageZones = passageZones; this.hold = hold; this.exits = exits; this.navigation = navigation;
        this.session = session; this.player = player; this.runState = runState; this.crossingLearning = crossingLearning; this.userPortals = userPortals;
        this.settings = settings; this.runtime = runtime; this.world = world;
        activity = new HunterCrossingActivity(session, world, runtime, navigation);
        HunterMotifRules rules = new HunterMotifRules(settings, runtime::log, runtime::lavaColumns);
        eligibility = new HunterCrossingEligibility(this::overworldTrailExhausted);
        ends = new HunterEndRetention(() -> java.util.Collections.unmodifiableList(skips), skips::add, passageZones, navigation, session, player, runState, runtime);
        candidates = new HunterCandidates(settings, navigation.highways(), rules, dimension -> runtime.regions().grid(dimension));
        motifs = new HunterMotifRetention(this, runtime, player, navigation, settings, session, passageZones, rules,
            new HunterMotifDetector(settings, navigation.highways(), rules, exclusion));
    }

}
