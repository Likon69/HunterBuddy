package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class HunterSkipMemory {
    private final HunterRoute route;
    private final HunterSquareProjection projection = new HunterSquareProjection();
    private final Set<String> unknownPaths = new HashSet<>();

    HunterSkipMemory(HunterRoute route) { this.route = route; }

    void retain(long since) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || !route.following()) return;
        for (HunterNode node : grid.nodes.values().stream().toList()) {
            if (node.dimension != route.dimension() || node.kind != HunterNode.Kind.SQUARE && node.kind != HunterNode.Kind.STOP || node.seenAt < since) continue;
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

    void retainEnd(long cell, ChunkEra era, List<String> segments) {
        HunterCrossing crossing = route.openCrossing();
        if (crossing != null && Math.hypot(HunterCell.x(cell) + .5 - crossing.destination().x() / 16,
            HunterCell.z(cell) + .5 - crossing.destination().z() / 16) < route.vd()) return;
        HunterNode known = route.skips.stream().filter(node -> node.dimension == route.dimension() && node.kind == HunterNode.Kind.END
            && Math.hypot(node.chunkX - HunterCell.x(cell), node.chunkZ - HunterCell.z(cell)) < route.vd()).findFirst().orElse(null);
        if (known != null) {
            if (known.skip == null) route.endCandidate = key(known);
            return;
        }
        HunterNode node = new HunterNode(route.dimension(), HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.END,
            HunterNode.Square.NONE, 0, era, segments, System.currentTimeMillis());
        HunterGrid grid = route.runtime.regions().grid();
        if (grid != null) grid.putNode(node);
        route.skips.add(node.snapshot());
        route.endCandidate = key(node);
        route.runtime.log("SKIP_RETAINED kind=END node=" + node.id + " dim=" + node.dimension);
    }

    HunterNode best() {
        for (HunterNode node : route.skips) {
            HunterGrid grid = route.runtime.regions().grid(node.dimension);
            HunterNode current = grid == null ? null : grid.nodes.get(node.id);
            if (current != null && current.skip != null) node.skip = current.skip;
            if (node.skip == null && oppositeCrossing(node)) {
                node.skip = HunterNode.Skip.EXPLORED;
                if (current != null) { current.skip = node.skip; grid.touch(node.chunkX, node.chunkZ); }
            }
            if (node.skip != null && key(node).equals(route.endCandidate)) route.endCandidate = "";
        }
        if (route.crossingRefused) return null;
        HunterNode end = route.skips.stream().filter(node -> node.dimension == route.dimension() && node.skip == null
            && key(node).equals(route.endCandidate)).findFirst().orElse(null);
        if (end != null) return end;
        return route.skips.stream().filter(node -> node.dimension == route.dimension() && node.skip == null && knownPath(node))
            .min(Comparator.comparingDouble((HunterNode node) -> route.distance(HunterCell.key(node.chunkX, node.chunkZ)))
                .thenComparing(node -> node.id)).orElse(null);
    }

    private boolean knownPath(HunterNode node) {
        if (route.navigation.knownLine(route.runtime.regions().grid(node.dimension), node.dimension,
            route.world.feet().getX() / 16.0, route.world.feet().getZ() / 16.0, HunterCell.key(node.chunkX, node.chunkZ))) return true;
        if (unknownPaths.add(key(node))) route.runtime.log("SKIP_SKIPPED_UNKNOWN_PATH node=" + node.id);
        return false;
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

    private HunterNode retained(HunterNode node) {
        return route.skips.stream().filter(known -> known.dimension == node.dimension && known.id.equals(node.id)).findFirst().orElse(null);
    }

    private void synchronize(HunterNode node) {
        HunterNode known = retained(node);
        if (known == null) return;
        if (node.skip != null) known.skip = node.skip;
        else if (known.skip != null) node.skip = known.skip;
        known.score = node.score;
    }

    private boolean oppositeCrossing(HunterNode node) {
        HunterWindow window = node.kind == HunterNode.Kind.SQUARE ? projection.project(node).window()
            : new HunterWindow((int) Math.floor(node.dimension.project(node.chunkX * 16.0)) - 1,
                (int) Math.floor(node.dimension.project(node.chunkZ * 16.0)) - 1,
                (int) Math.ceil(node.dimension.project((node.chunkX + 1) * 16.0)),
                (int) Math.ceil(node.dimension.project((node.chunkZ + 1) * 16.0)));
        return route.crossings.stream().anyMatch(crossing ->
            crossing.from() == node.dimension.opposite() && window.contains(crossing.source().x(), crossing.source().z())
                || crossing.to() == node.dimension.opposite() && window.contains(crossing.destination().x(), crossing.destination().z()));
    }

    private String key(HunterNode node) { return node.dimension + ":" + node.id; }

    private boolean nearHub(HunterGrid grid, HunterNode node) {
        int radius = route.tuning().hubRadius();
        return grid.nodeIndex.query(node.chunkX - radius, node.chunkZ - radius, node.chunkX + radius, node.chunkZ + radius).stream()
            .anyMatch(hub -> hub.kind == HunterNode.Kind.HUB && Math.hypot(hub.x() - node.x(), hub.z() - node.z()) <= radius * 16.0);
    }
}
