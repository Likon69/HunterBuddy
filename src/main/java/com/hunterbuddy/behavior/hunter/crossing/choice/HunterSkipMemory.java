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
        HunterGrid grid = this.runtime.regions().grid();
        if (!this.branch.following()) {
            if (!retentionSkipped) this.runtime.log("SKIP_RETAIN_SKIPPED reason=not-following");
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
            if (node.dimension() != this.session.dimension() || node.kind() != HunterNode.Kind.SQUARE && node.kind() != HunterNode.Kind.STOP) continue;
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
            if (this.navigation.highways().distance(node.dimension(), node.x(), node.z()) <= this.navigation.tuning().highwayTolerance()) {
                noteNotRetained(node, "highway", since); continue; }
            if (nearHub(grid, node)) { noteNotRetained(node, "near-hub", since); continue; }
            if (retained(node) == null) {
                this.skips.add(node.snapshot());
                this.runtime.log("SKIP_RETAINED kind=" + node.kind() + " node=" + node.id() + " dim=" + node.dimension() + " side=" + node.side());
            } else synchronize(node);
        }
    }

    private void noteNotRetained(HunterNode node, String reason, long since) {
        if (node.skip() != null || retained(node) != null || !notRetained.add(node.id())) return;
        this.runtime.log("SKIP_NOT_RETAINED kind=" + node.kind() + " node=" + node.id() + " reason=" + reason
            + (reason.equals("seenAt-before-since") ? " ageMs=" + (since - node.seenAt()) : ""));
    }

    public boolean crossingPostponed() {
        long left = this.runtime.nearbyPlayerMillisLeft(this.player.epochMs());
        boolean now = left > 0;
        if (now && !postponed) this.runtime.log("CROSSING_POSTPONED reason=PLAYER_NEAR radius=" + this.settings.integer("player-radius") + " ms_left=" + left);
        postponed = now;
        return now;
    }

    private void refreshValuesWhenStale() {
        if (this.runState.clockTick() - valuesAt >= VALUE_REFRESH_TICKS) refreshValuesNow();
    }

    private void refreshValuesNow() {
        valuesAt = this.runState.clockTick();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        for (HunterNode node : this.skips) {
            if (valued(node)) assess(node, cells);
        }
    }

    private boolean valued(HunterNode node) {
        return node.dimension() == this.session.dimension() && node.skip() == null && !node.late() && !always(node) && node.kind() != HunterNode.Kind.END && eligible(node);
    }

    boolean eligible(HunterNode node) {
        HunterCrossingEligibility.Verdict verdict = eligibility.of(node);
        if (!verdict.equals(zoned.put(identity(node), verdict))) this.runtime.log("CROSSING_ZONE node=" + node.id() + " zone=" + verdict.mode()
            + " eligible=" + verdict.eligible() + " reason=" + verdict.reason());
        return verdict.eligible();
    }

    private static boolean always(HunterNode node) {
        return node.kind() == HunterNode.Kind.END && node.confirmedEnd() || node.square() == HunterNode.Square.SEEN_PORTAL
            || node.square() == HunterNode.Square.OWN_PORTAL || node.user();
    }

    private void assess(HunterNode node, Long2ByteMap cells) {
        double detour = detourChunks(node, cells);
        if (Double.isNaN(detour) || Double.isInfinite(detour)) {
            node.recordDecision(HunterCrossingValue.OBSERVE);
            return;
        }
        HunterCandidate candidate = candidates.of(node, detour, this.player.epochMs());
        classified.put(identity(node), candidate.classes());
        HunterVerdict verdict = this.crossingLearning.crossingValue().evaluate(candidate, this.crossingLearning.knowledge().learning(),
            this.crossingLearning.knowledge().cost(), this.crossingLearning.knowledge().gain());
        node.noteCrossingDecision(verdict.cross() ? HunterCrossingValue.CROSS : HunterCrossingValue.OBSERVE, verdict.ratio());
        String line = verdict.describe(node.id());
        if (this.crossingLearning.crossingValue().weakOnly(candidate)) line += " reason=weak-only";
        if (!line.equals(decided.put(identity(node), line))) this.runtime.log("SIGNAL_DECISION " + line);
    }

    public List<String> classesOf(HunterNode node) {
        List<String> known = classified.get(identity(node));
        return known != null ? known : candidates.of(node, 0, this.player.epochMs()).classes();
    }

    static String identity(HunterNode node) { return node.dimension() + ":" + node.id(); }

    private double detourChunks(HunterNode node, Long2ByteMap cells) {
        return ahead(node) ? 0 : travelDistance(node, cells);
    }

    private boolean ahead(HunterNode node) {
        double dx = node.x() - this.player.x();
        double dz = node.z() - this.player.z();
        return dx * Math.cos(this.branch.heading()) + dz * Math.sin(this.branch.heading()) >= 0;
    }

    public HunterNode portalNear(long cell) {
        return this.skips.stream().filter(node -> node.dimension() == this.session.dimension() && node.square() == HunterNode.Square.SEEN_PORTAL && node.skip() == null)
            .filter(this::usableSeenNode)
            .filter(node -> Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)) <= this.navigation.vd())
            .min(Comparator.comparingDouble((HunterNode node) -> Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)))
                .thenComparing(node -> node.id())).orElse(null);
    }

    private void retainSeenPortals(HunterGrid grid) {
        new HunterPortalFrames(this.world, this.runtime::log, this.userPortals).refresh(grid);
        for (HunterPortal portal : this.userPortals.crossable(this.session.dimension(), grid.portals().values())) {
            if (grid.portalReadings().shape(portal.id()) == null) continue;
            if (this.failedPortals.contains(HunterPortalGeometry.portalKey(this.session.dimension(), portal))) continue;
            int x = (int) Math.floor(portal.x() / 16);
            int z = (int) Math.floor(portal.z() / 16);
            if (this.navigation.highways().distance(this.session.dimension(), portal.x(), portal.z()) <= this.navigation.tuning().highwayTolerance()) continue;
            HunterNode node = new HunterNode(this.session.dimension(), x, z, HunterNode.Kind.STOP, HunterNode.Square.SEEN_PORTAL, 0,
                this.navigation.era(grid, this.session.dimension(), x, z), List.of(), this.player.epochMs()).withPortalFrame(portal.id());
            migrateSeenNodes(grid, node, portal);
            this.passageZones.openPortalCorridor(node);
            if (retained(node) != null) continue;
            HunterNode stored = grid.nodes().getOrDefault(node.id(), node);
            stored.noteInspected(true);
            if (oppositeCrossing(stored)) stored.noteSkip(HunterNode.Skip.EXPLORED);
            if (stored == node) grid.putNode(stored);
            grid.touch(x, z);
            this.skips.add(stored.snapshot());
            this.runtime.log("SKIP_RETAINED kind=" + stored.kind() + " node=" + stored.id() + " dim=" + stored.dimension() + " portal=" + portal.id());
        }
    }

    public boolean retainEnd(long cell, ChunkEra era, List<String> segments, boolean late, String endReason) {
        HunterCrossing crossing = this.passageZones.openCrossing();
        if (crossing != null && Math.hypot(HunterCell.x(cell) + .5 - crossing.destination().x() / 16,
            HunterCell.z(cell) + .5 - crossing.destination().z() / 16) < this.navigation.vd()) return false;
        HunterNode known = this.skips.stream().filter(node -> node.dimension() == this.session.dimension() && node.kind() == HunterNode.Kind.END
            && Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)) < this.navigation.vd()).findFirst().orElse(null);
        if (known != null) {
            boolean changed = known.late() && !late;
            if (changed) {
                known.noteLate(false);
                HunterGrid grid = this.runtime.regions().grid(known.dimension());
                HunterNode current = grid == null ? null : grid.nodes().get(known.id());
                if (current != null) {
                    current.noteLate(false);
                    grid.touch(current.chunkX(), current.chunkZ());
                }
            }
            if (known.skip() == null && !known.late()) this.runState.noteEndCandidate(key(known));
            else if (key(known).equals(this.runState.endCandidate())) this.runState.noteEndCandidate("");
            if (changed) this.runtime.log("SKIP_RETAINED kind=END late=" + known.late() + " node=" + known.id() + " dim=" + known.dimension() + " end=" + endReason);
            return true;
        }
        HunterNode node = new HunterNode(this.session.dimension(), HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.END,
            HunterNode.Square.NONE, 0, era, segments, this.player.epochMs());
        node.noteLate(late);
        HunterGrid grid = this.runtime.regions().grid();
        if (grid != null) grid.putNode(node);
        this.skips.add(node.snapshot());
        if (!late) this.runState.noteEndCandidate(key(node));
        this.runtime.log("SKIP_RETAINED kind=END late=" + late + " node=" + node.id() + " dim=" + node.dimension() + " end=" + endReason);
        return true;
    }

    private void migrateSeenNodes(HunterGrid grid, HunterNode node, HunterPortal portal) {
        var legacy = Stream.concat(grid.nodes().values().stream(), this.skips.stream())
            .filter(known -> known.dimension() == node.dimension() && known.square() == HunterNode.Square.SEEN_PORTAL
                && HunterPortalGeometry.legacyFrame(known) && HunterPortalGeometry.matchesFrame(known, portal,
                    grid.portalReadings().shape(portal.id()))).distinct().toList();
        for (HunterNode known : legacy) {
            node.migrateObservedStatus(known);
            grid.removeNode(known.id(), false);
            this.skips.removeIf(retained -> retained.dimension() == known.dimension() && retained.id().equals(known.id()));
        }
        HunterNode stored = grid.nodes().get(node.id());
        if (stored != null && node.skip() != null) stored.noteSkip(node.skip());
        HunterNode retained = retained(node);
        if (retained != null && node.skip() != null) retained.noteSkip(node.skip());
    }

    public void confirmEnd(long cell) {
        for (HunterNode node : this.skips) {
            if (node.dimension() != this.session.dimension() || node.kind() != HunterNode.Kind.END
                || Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)) >= this.navigation.vd()) continue;
            node.noteConfirmedEnd(true);
            HunterGrid grid = this.runtime.regions().grid(node.dimension());
            HunterNode current = grid == null ? null : grid.nodes().get(node.id());
            if (current != null) { current.noteConfirmedEnd(true); grid.touch(current.chunkX(), current.chunkZ()); }
        }
    }

    private String forcedKey;

    private boolean forced(HunterNode node) { return forcedKey != null && key(node).equals(forcedKey); }
    public void force(HunterNode node) { forcedKey = node == null ? null : key(node); }

    public boolean orderedUserDueNow() {
        if (forcedKey == null) return false;
        HunterNode node = this.skips.stream().filter(candidate -> candidate.user() && forced(candidate)).findFirst().orElse(null);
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

    public HunterNode best() {
        synchronizeStatuses();
        if (this.hold.crossingRefused()) return null;
        HunterNode forced = forcedKey == null ? null : this.skips.stream().filter(known -> key(known).equals(forcedKey)).findFirst().orElse(null);
        if (forced != null && forced.skip() == null && forced.dimension() == this.session.dimension()) return forced;
        refreshValuesWhenStale();
        HunterNode end = this.skips.stream().filter(node -> node.dimension() == this.session.dimension() && node.skip() == null && !node.late() && node.confirmedEnd()
            && key(node).equals(this.runState.endCandidate()) && eligible(node)).findFirst().orElse(null);
        if (end != null) return end;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return this.skips.stream().filter(node -> {
            return node.dimension() == this.session.dimension() && node.skip() == null && !node.late() && crossable(node) && knownPath(node, cells);
        })
            .min(preference(cells)).orElse(null);
    }

    public HunterNode nowBest() {
        synchronizeStatuses();
        if (this.hold.crossingRefused()) { noteNotNow("crossing-refused"); return null; }
        refreshValuesWhenStale();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        activity.beginSelection();
        HunterNode next = this.skips.stream().filter(this::dueNow).filter(node -> knownNowPath(node, cells))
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
        if (node.dimension() != this.session.dimension()) return "dimension";
        if (node.skip() != null) return "finished";
        if (node.late()) return "late";
        if (node.kind() == HunterNode.Kind.END) return "end";
        if (!decided) return "decision";
        if (!eligible(node)) return "ineligible";
        if (!forced(node) && this.navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())) > this.settings.integer("crossing-now-chunks")) return "distance";
        return null;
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

    private boolean crossable(HunterNode node) {
        if (node.kind() == HunterNode.Kind.END && !node.confirmedEnd() || !eligible(node)) return false;
        if (node.square() == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return false;
        return always(node) || HunterCrossingValue.CROSS.equals(node.decision());
    }

    boolean usableSeenNode(HunterNode node) {
        if (HunterPortalGeometry.legacyFrame(node)) return false;
        HunterGrid grid = this.runtime.regions().grid(node.dimension());
        return grid != null && this.userPortals.crossable(node.dimension(), grid.portals().values()).stream()
            .anyMatch(portal -> (int) Math.floor(portal.x() / 16) == node.chunkX() && (int) Math.floor(portal.z() / 16) == node.chunkZ()
                && HunterPortalGeometry.matchesFrame(node, portal, grid.portalReadings().shape(portal.id()))
                && !this.failedPortals.contains(HunterPortalGeometry.portalKey(node.dimension(), portal)));
    }

    public HunterNode lateBest() {
        synchronizeStatuses();
        if (this.hold.crossingRefused()) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return this.skips.stream().filter(node -> node.dimension() == this.session.dimension() && node.kind() == HunterNode.Kind.END && node.confirmedEnd()
                && node.skip() == null && node.late() && eligible(node) && knownPath(node, cells))
            .min(Comparator.<HunterNode>comparingInt(this::approachFailures)
                .thenComparingDouble((HunterNode node) -> travelDistance(node, cells))
                .thenComparing(node -> node.id())).orElse(null);
    }

    private void synchronizeStatuses() {
        for (HunterNode node : this.skips) {
            HunterGrid grid = this.runtime.regions().grid(node.dimension());
            HunterNode current = grid == null ? null : grid.nodes().get(node.id());
            if (current != null) {
                node.synchronizeStatus(current);
            }
            if (node.skip() == null && !node.user() && oppositeCrossing(node)) {
                node.noteSkip(HunterNode.Skip.EXPLORED);
                if (current != null) { current.noteSkip(node.skip()); grid.touch(node.chunkX(), node.chunkZ()); }
            }
        }
        if (this.skips.stream().noneMatch(node -> node.skip() == null && !node.late() && key(node).equals(this.runState.endCandidate()))) this.runState.noteEndCandidate("");
    }

    private boolean knownPath(HunterNode node, Long2ByteMap cells) {
        double length = travelDistance(node, cells);
        if (Double.isNaN(length)) { this.choice.markFieldPending(); return false; }
        if (Double.isFinite(length)) return true;
        if (unknownPaths.add(key(node))) this.runtime.log("SKIP_SKIPPED_UNKNOWN_PATH node=" + node.id() + " reason="
            + this.navigation.unreachableReason(HunterCell.key(node.chunkX(), node.chunkZ())));
        return false;
    }

    private double travelDistance(HunterNode node, Long2ByteMap cells) {
        return this.navigation.travelDistance(this.runtime.regions().grid(node.dimension()), this.player.feet().getX() / 16.0, this.player.feet().getZ() / 16.0,
            HunterCell.key(node.chunkX(), node.chunkZ()), cells);
    }

    public CompletableFuture<Void> mark(HunterNode node, HunterNode.Skip status) {
        node.noteSkip(status);
        if (key(node).equals(this.runState.endCandidate())) this.runState.noteEndCandidate("");
        synchronize(node);
        if (!this.runtime.regions().regionReady(node.dimension(), node.x(), node.z())) return null;
        HunterGrid grid = this.runtime.regions().grid(node.dimension());
        HunterNode current = grid.nodes().get(node.id());
        if (current == null) grid.putNode(node.snapshot());
        else { current.noteSkip(status); grid.touch(node.chunkX(), node.chunkZ()); }
        return this.runtime.regions().save(node.dimension(), HunterRegion.key(node.chunkX(), node.chunkZ()));
    }

    HunterNode retained(HunterNode node) {
        return this.skips.stream().filter(known -> known.dimension() == node.dimension() && known.id().equals(node.id())).findFirst().orElse(null);
    }

    private void synchronize(HunterNode node) {
        HunterNode known = retained(node);
        if (known == null) return;
        if (node.skip() != null) known.noteSkip(node.skip());
        else if (known.skip() != null) node.noteSkip(known.skip());
        known.synchronizeScore(node);
    }

    boolean oppositeCrossing(HunterNode node) {
        HunterWindow window = node.kind() == HunterNode.Kind.SQUARE ? projection.project(node).window()
            : new HunterWindow((int) Math.floor(node.dimension().project(node.chunkX() * 16.0)) - 1,
                (int) Math.floor(node.dimension().project(node.chunkZ() * 16.0)) - 1,
                (int) Math.ceil(node.dimension().project((node.chunkX() + 1) * 16.0)),
                (int) Math.ceil(node.dimension().project((node.chunkZ() + 1) * 16.0)));
        return this.passageZones.crossingsStream().anyMatch(crossing ->
            crossing.from() == node.dimension().opposite() && window.contains(crossing.source().x(), crossing.source().z())
                || crossing.to() == node.dimension().opposite() && window.contains(crossing.destination().x(), crossing.destination().z()));
    }

    private static int crossingClass(HunterNode node) {
        if (node.kind() == HunterNode.Kind.END) return 0;
        if (node.square() == HunterNode.Square.SEEN_PORTAL) return 1;
        return node.square() == HunterNode.Square.OWN_PORTAL ? 2 : 3;
    }

    private String key(HunterNode node) { return node.dimension() + ":" + node.id(); }
    private boolean nearHub(HunterGrid grid, HunterNode node) { return hubs.near(grid, node, this.navigation.tuning().hubRadius()); }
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

    private boolean overworldTrailExhausted() { return this.branch.frontierExhausted() && this.exits.open(HunterDimension.OVERWORLD).isEmpty(); }

    public HunterSkipMemory(HunterBranchRun branch, HunterBranchChoice choice, HunterPassageZones passageZones, HunterCrossingHold hold, HunterExitRegistry exits,
        HunterNavigation navigation, HunterRouteSession session, HunterPlayerView player, HunterRunState runState,
        HunterCrossingLearning crossingLearning, HunterUserPortals userPortals, HunterSettings settings, HunterRouteRuntime runtime,
        WorldReader world) {
        this.branch = branch; this.choice = choice; this.passageZones = passageZones; this.hold = hold; this.exits = exits; this.navigation = navigation;
        this.session = session; this.player = player; this.runState = runState; this.crossingLearning = crossingLearning; this.userPortals = userPortals;
        this.settings = settings; this.runtime = runtime; this.world = world;
        activity = new HunterCrossingActivity(session, world, runtime, navigation);
        HunterMotifRules rules = new HunterMotifRules(settings);
        eligibility = new HunterCrossingEligibility(this::overworldTrailExhausted);
        candidates = new HunterCandidates(settings, navigation.highways(), rules, dimension -> runtime.regions().grid(dimension));
        motifs = new HunterMotifRetention(this, runtime, player, navigation, settings, session, passageZones, rules,
            new HunterMotifDetector(settings, navigation.highways(), rules, exclusion));
    }

}
