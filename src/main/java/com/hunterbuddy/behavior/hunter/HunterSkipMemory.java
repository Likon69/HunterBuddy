package com.hunterbuddy.behavior.hunter;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public final class HunterSkipMemory {
    private static final long VALUE_REFRESH_TICKS = 20;
    private final HunterRoute route;
    private final HunterSquareProjection projection = new HunterSquareProjection();
    private final HunterHubProximity hubs = new HunterHubProximity();
    private final HunterPortalExclusion exclusion = new HunterPortalExclusion();
    private final HunterCandidates candidates;
    private final HunterMotifRetention motifs;
    private final Set<String> unknownPaths = new HashSet<>();
    private final Map<String, String> decided = new HashMap<>();
    private final Map<String, List<String>> classified = new HashMap<>();
    private long valuesAt = -VALUE_REFRESH_TICKS;
    private boolean postponed;

    HunterSkipMemory(HunterRoute route) {
        this.route = route;
        HunterMotifRules rules = new HunterMotifRules(route.settings);
        candidates = new HunterCandidates(route.settings, route.highways, rules, dimension -> route.runtime.regions().grid(dimension));
        motifs = new HunterMotifRetention(route, this, rules, new HunterMotifDetector(route.settings, route.highways, rules, exclusion));
    }

    void retain(long since) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || !route.following()) return;
        retainTopology(grid, since);
        retainSeenPortals(grid);
        motifs.retain(grid);
        refreshValuesNow();
    }

    private void retainTopology(HunterGrid grid, long since) {
        for (HunterNode node : grid.nodes.values().stream().toList()) {
            if (node.dimension != route.dimension() || node.kind != HunterNode.Kind.SQUARE && node.kind != HunterNode.Kind.STOP || node.seenAt < since) continue;
            if (node.square == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) continue;
            if (node.skip != null) { synchronize(node); continue; }
            if (oppositeCrossing(node)) {
                node.skip = HunterNode.Skip.EXPLORED;
                synchronize(node);
                grid.touch(node.chunkX, node.chunkZ);
                continue;
            }
            if (route.highways.distance(node.dimension, node.x(), node.z()) <= route.tuning().highwayTolerance() || nearHub(grid, node)) continue;
            if (retained(node) == null) {
                route.skips.add(node.snapshot());
                route.runtime.log("SKIP_RETAINED kind=" + node.kind + " node=" + node.id + " dim=" + node.dimension + " side=" + node.side);
            } else synchronize(node);
        }
    }

    boolean crossingPostponed() {
        long left = route.runtime.nearbyPlayerMillisLeft(route.player.epochMs());
        boolean now = left > 0;
        if (now && !postponed) route.runtime.log("CROSSING_POSTPONED reason=PLAYER_NEAR radius=" + route.settings.integer("player-radius") + " ms_left=" + left);
        postponed = now;
        return now;
    }

    private void refreshValuesWhenStale() {
        if (route.clockTick - valuesAt >= VALUE_REFRESH_TICKS) refreshValuesNow();
    }

    private void refreshValuesNow() {
        valuesAt = route.clockTick;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        for (HunterNode node : route.skips) {
            if (valued(node)) assess(node, cells);
        }
    }

    private boolean valued(HunterNode node) {
        return node.dimension == route.dimension() && node.skip == null && !node.late && !always(node) && node.kind != HunterNode.Kind.END;
    }

    private static boolean always(HunterNode node) {
        return node.kind == HunterNode.Kind.END && node.confirmedEnd || node.square == HunterNode.Square.SEEN_PORTAL || node.square == HunterNode.Square.OWN_PORTAL;
    }

    private void assess(HunterNode node, Long2ByteMap cells) {
        double detour = detourChunks(node, cells);
        if (Double.isNaN(detour) || Double.isInfinite(detour)) {
            node.decision = HunterCrossingValue.OBSERVE;
            return;
        }
        HunterCandidate candidate = candidates.of(node, detour, route.player.epochMs());
        classified.put(identity(node), candidate.classes());
        HunterVerdict verdict = route.crossingValue.evaluate(candidate, route.knowledge.learning(), route.knowledge.cost(), route.knowledge.gain());
        node.decision = verdict.cross() ? HunterCrossingValue.CROSS : HunterCrossingValue.OBSERVE;
        node.crossingRatio = verdict.ratio();
        String line = verdict.describe(node.id);
        if (route.crossingValue.weakOnly(candidate)) line += " reason=weak-only";
        if (!line.equals(decided.put(identity(node), line))) route.runtime.log("SIGNAL_DECISION " + line);
    }

    List<String> classesOf(HunterNode node) {
        List<String> known = classified.get(identity(node));
        return known != null ? known : candidates.of(node, 0, route.player.epochMs()).classes();
    }

    private static String identity(HunterNode node) { return node.dimension + ":" + node.id; }

    private double detourChunks(HunterNode node, Long2ByteMap cells) {
        return ahead(node) ? 0 : travelDistance(node, cells);
    }

    private boolean ahead(HunterNode node) {
        double dx = node.x() - route.player.x();
        double dz = node.z() - route.player.z();
        return dx * Math.cos(route.heading) + dz * Math.sin(route.heading) >= 0;
    }

    HunterNode portalNear(long cell) {
        return route.skips.stream().filter(node -> node.dimension == route.dimension() && node.square == HunterNode.Square.SEEN_PORTAL && node.skip == null)
            .filter(this::usableSeenNode)
            .filter(node -> Math.hypot(node.chunkX - HunterCell.x(cell), node.chunkZ - HunterCell.z(cell)) <= route.vd())
            .min(Comparator.comparingDouble((HunterNode node) -> Math.hypot(node.chunkX - HunterCell.x(cell), node.chunkZ - HunterCell.z(cell)))
                .thenComparing(node -> node.id)).orElse(null);
    }

    private void retainSeenPortals(HunterGrid grid) {
        new HunterPortalFrames(route.world, route.runtime::log, route.userPortals).refresh(grid);
        for (HunterPortal portal : route.userPortals.crossable(route.dimension(), grid.portals.values())) {
            if (grid.portalReadings.shape(portal.id()) == null) continue;
            if (route.failedPortals.contains(HunterPortalGeometry.portalKey(route.dimension(), portal))) continue;
            int x = (int) Math.floor(portal.x() / 16);
            int z = (int) Math.floor(portal.z() / 16);
            if (route.highways.distance(route.dimension(), portal.x(), portal.z()) <= route.tuning().highwayTolerance()) continue;
            HunterNode node = new HunterNode(route.dimension(), x, z, HunterNode.Kind.STOP, HunterNode.Square.SEEN_PORTAL, 0,
                route.navigation.era(grid, route.dimension(), x, z), List.of(), route.player.epochMs()).withPortalFrame(portal.id());
            migrateSeenNodes(grid, node, portal);
            route.openPortalCorridor(node);
            if (retained(node) != null) continue;
            HunterNode stored = grid.nodes.getOrDefault(node.id, node);
            stored.inspected = true;
            if (oppositeCrossing(stored)) stored.skip = HunterNode.Skip.EXPLORED;
            if (stored == node) grid.putNode(stored);
            grid.touch(x, z);
            route.skips.add(stored.snapshot());
            route.runtime.log("SKIP_RETAINED kind=" + stored.kind + " node=" + stored.id + " dim=" + stored.dimension + " portal=" + portal.id());
        }
    }

    boolean retainEnd(long cell, ChunkEra era, List<String> segments, boolean late, String endReason) {
        HunterCrossing crossing = route.openCrossing();
        if (crossing != null && Math.hypot(HunterCell.x(cell) + .5 - crossing.destination().x() / 16,
            HunterCell.z(cell) + .5 - crossing.destination().z() / 16) < route.vd()) return false;
        HunterNode known = route.skips.stream().filter(node -> node.dimension == route.dimension() && node.kind == HunterNode.Kind.END
            && Math.hypot(node.chunkX - HunterCell.x(cell), node.chunkZ - HunterCell.z(cell)) < route.vd()).findFirst().orElse(null);
        if (known != null) {
            boolean changed = known.late && !late;
            if (changed) {
                known.late = false;
                HunterGrid grid = route.runtime.regions().grid(known.dimension);
                HunterNode current = grid == null ? null : grid.nodes.get(known.id);
                if (current != null) {
                    current.late = false;
                    grid.touch(current.chunkX, current.chunkZ);
                }
            }
            if (known.skip == null && !known.late) route.endCandidate = key(known);
            else if (key(known).equals(route.endCandidate)) route.endCandidate = "";
            if (changed) route.runtime.log("SKIP_RETAINED kind=END late=" + known.late + " node=" + known.id + " dim=" + known.dimension + " end=" + endReason);
            return true;
        }
        HunterNode node = new HunterNode(route.dimension(), HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.END,
            HunterNode.Square.NONE, 0, era, segments, route.player.epochMs());
        node.late = late;
        HunterGrid grid = route.runtime.regions().grid();
        if (grid != null) grid.putNode(node);
        route.skips.add(node.snapshot());
        if (!late) route.endCandidate = key(node);
        route.runtime.log("SKIP_RETAINED kind=END late=" + late + " node=" + node.id + " dim=" + node.dimension + " end=" + endReason);
        return true;
    }

    private void migrateSeenNodes(HunterGrid grid, HunterNode node, HunterPortal portal) {
        var legacy = Stream.concat(grid.nodes.values().stream(), route.skips.stream())
            .filter(known -> known.dimension == node.dimension && known.square == HunterNode.Square.SEEN_PORTAL
                && HunterPortalGeometry.legacyFrame(known) && HunterPortalGeometry.matchesFrame(known, portal,
                    grid.portalReadings.shape(portal.id()))).distinct().toList();
        for (HunterNode known : legacy) {
            if (known.skip != null) node.skip = known.skip;
            node.inspected |= known.inspected;
            grid.removeNode(known.id, false);
            route.skips.removeIf(retained -> retained.dimension == known.dimension && retained.id.equals(known.id));
        }
        HunterNode stored = grid.nodes.get(node.id);
        if (stored != null && node.skip != null) stored.skip = node.skip;
        HunterNode retained = retained(node);
        if (retained != null && node.skip != null) retained.skip = node.skip;
    }

    void confirmEnd(long cell) {
        for (HunterNode node : route.skips) {
            if (node.dimension != route.dimension() || node.kind != HunterNode.Kind.END
                || Math.hypot(node.chunkX - HunterCell.x(cell), node.chunkZ - HunterCell.z(cell)) >= route.vd()) continue;
            node.confirmedEnd = true;
            HunterGrid grid = route.runtime.regions().grid(node.dimension);
            HunterNode current = grid == null ? null : grid.nodes.get(node.id);
            if (current != null) { current.confirmedEnd = true; grid.touch(current.chunkX, current.chunkZ); }
        }
    }

    HunterNode best() {
        synchronizeStatuses();
        if (route.crossingRefused) return null;
        refreshValuesWhenStale();
        HunterNode end = route.skips.stream().filter(node -> node.dimension == route.dimension() && node.skip == null && !node.late && node.confirmedEnd
            && key(node).equals(route.endCandidate)).findFirst().orElse(null);
        if (end != null) return end;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return route.skips.stream().filter(node -> node.dimension == route.dimension() && node.skip == null && !node.late && crossable(node) && knownPath(node, cells))
            .min(preference(cells)).orElse(null);
    }

    HunterNode nowBest() {
        synchronizeStatuses();
        if (route.crossingRefused) return null;
        refreshValuesWhenStale();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return route.skips.stream().filter(this::dueNow).filter(node -> knownPath(node, cells)).min(preference(cells)).orElse(null);
    }

    private boolean dueNow(HunterNode node) {
        if (node.square == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return false;
        boolean decided = node.square == HunterNode.Square.SEEN_PORTAL || HunterCrossingValue.CROSS.equals(node.decision);
        return node.dimension == route.dimension() && node.skip == null && !node.late && node.kind != HunterNode.Kind.END && decided
            && route.distance(HunterCell.key(node.chunkX, node.chunkZ)) <= route.settings.integer("crossing-now-chunks");
    }

    private Comparator<HunterNode> preference(Long2ByteMap cells) {
        return Comparator.comparingInt(HunterSkipMemory::crossingClass)
            .thenComparingInt(route::approachFailures)
            .thenComparing(Comparator.comparingDouble((HunterNode node) -> node.crossingRatio).reversed())
            .thenComparingDouble(node -> travelDistance(node, cells))
            .thenComparing(node -> node.id);
    }

    private boolean crossable(HunterNode node) {
        if (node.kind == HunterNode.Kind.END && !node.confirmedEnd) return false;
        if (node.square == HunterNode.Square.SEEN_PORTAL && !usableSeenNode(node)) return false;
        return always(node) || HunterCrossingValue.CROSS.equals(node.decision);
    }

    boolean usableSeenNode(HunterNode node) {
        if (HunterPortalGeometry.legacyFrame(node)) return false;
        HunterGrid grid = route.runtime.regions().grid(node.dimension);
        return grid != null && route.userPortals.crossable(node.dimension, grid.portals.values()).stream()
            .anyMatch(portal -> (int) Math.floor(portal.x() / 16) == node.chunkX && (int) Math.floor(portal.z() / 16) == node.chunkZ
                && HunterPortalGeometry.matchesFrame(node, portal, grid.portalReadings.shape(portal.id()))
                && !route.failedPortals.contains(HunterPortalGeometry.portalKey(node.dimension, portal)));
    }

    HunterNode lateBest() {
        synchronizeStatuses();
        if (route.crossingRefused) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        return route.skips.stream().filter(node -> node.dimension == route.dimension() && node.kind == HunterNode.Kind.END && node.confirmedEnd
                && node.skip == null && node.late && knownPath(node, cells))
            .min(Comparator.<HunterNode>comparingInt(route::approachFailures)
                .thenComparingDouble((HunterNode node) -> travelDistance(node, cells))
                .thenComparing(node -> node.id)).orElse(null);
    }

    private void synchronizeStatuses() {
        for (HunterNode node : route.skips) {
            HunterGrid grid = route.runtime.regions().grid(node.dimension);
            HunterNode current = grid == null ? null : grid.nodes.get(node.id);
            if (current != null) {
                if (current.skip != null) node.skip = current.skip;
                node.late = current.late;
                node.confirmedEnd |= current.confirmedEnd;
            }
            if (node.skip == null && oppositeCrossing(node)) {
                node.skip = HunterNode.Skip.EXPLORED;
                if (current != null) { current.skip = node.skip; grid.touch(node.chunkX, node.chunkZ); }
            }
        }
        if (route.skips.stream().noneMatch(node -> node.skip == null && !node.late && key(node).equals(route.endCandidate))) route.endCandidate = "";
    }

    private boolean knownPath(HunterNode node, Long2ByteMap cells) {
        double length = travelDistance(node, cells);
        if (Double.isNaN(length)) { route.choice.markFieldPending(); return false; }
        if (Double.isFinite(length)) return true;
        if (unknownPaths.add(key(node))) route.runtime.log("SKIP_SKIPPED_UNKNOWN_PATH node=" + node.id + " reason=" + route.unreachableReason(HunterCell.key(node.chunkX, node.chunkZ)));
        return false;
    }

    private double travelDistance(HunterNode node, Long2ByteMap cells) {
        return route.travelDistance(route.runtime.regions().grid(node.dimension), route.player.feet().getX() / 16.0, route.player.feet().getZ() / 16.0,
            HunterCell.key(node.chunkX, node.chunkZ), cells);
    }

    CompletableFuture<Void> mark(HunterNode node, HunterNode.Skip status) {
        node.skip = status;
        if (key(node).equals(route.endCandidate)) route.endCandidate = "";
        synchronize(node);
        if (!route.runtime.regions().regionReady(node.dimension, node.x(), node.z())) return null;
        HunterGrid grid = route.runtime.regions().grid(node.dimension);
        HunterNode current = grid.nodes.get(node.id);
        if (current == null) grid.putNode(node.snapshot());
        else { current.skip = status; grid.touch(node.chunkX, node.chunkZ); }
        return CompletableFuture.allOf(route.runtime.regions().save(node.dimension, HunterRegion.key(node.chunkX, node.chunkZ)),
            route.runtime.regions().savePilotState(route.pilotState()));
    }

    HunterNode retained(HunterNode node) {
        return route.skips.stream().filter(known -> known.dimension == node.dimension && known.id.equals(node.id)).findFirst().orElse(null);
    }

    private void synchronize(HunterNode node) {
        HunterNode known = retained(node);
        if (known == null) return;
        if (node.skip != null) known.skip = node.skip;
        else if (known.skip != null) node.skip = known.skip;
        known.score = node.score;
        known.late = node.late;
    }

    boolean oppositeCrossing(HunterNode node) {
        HunterWindow window = node.kind == HunterNode.Kind.SQUARE ? projection.project(node).window()
            : new HunterWindow((int) Math.floor(node.dimension.project(node.chunkX * 16.0)) - 1,
                (int) Math.floor(node.dimension.project(node.chunkZ * 16.0)) - 1,
                (int) Math.ceil(node.dimension.project((node.chunkX + 1) * 16.0)),
                (int) Math.ceil(node.dimension.project((node.chunkZ + 1) * 16.0)));
        return route.crossings.stream().anyMatch(crossing ->
            crossing.from() == node.dimension.opposite() && window.contains(crossing.source().x(), crossing.source().z())
                || crossing.to() == node.dimension.opposite() && window.contains(crossing.destination().x(), crossing.destination().z()));
    }

    private static int crossingClass(HunterNode node) {
        if (node.kind == HunterNode.Kind.END) return 0;
        if (node.square == HunterNode.Square.SEEN_PORTAL) return 1;
        return node.square == HunterNode.Square.OWN_PORTAL ? 2 : 3;
    }

    private String key(HunterNode node) { return node.dimension + ":" + node.id; }

    private boolean nearHub(HunterGrid grid, HunterNode node) { return hubs.near(grid, node, route.tuning().hubRadius()); }
}
