package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;

public final class HunterSkipMemory {
    private final HunterRoute route;
    private final HunterSquareProjection projection = new HunterSquareProjection();

    HunterSkipMemory(HunterRoute route) { this.route = route; }

    void retain(long since) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || !route.following()) return;
        for (HunterNode node : grid.nodes.values().stream().toList()) {
            if (node.dimension != route.dimension() || node.kind != HunterNode.Kind.SQUARE || node.seenAt < since) continue;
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
                route.runtime.log("SKIP_RETAINED node=" + node.id + " dim=" + node.dimension + " side=" + node.side);
            } else synchronize(node);
        }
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
        }
        if (route.crossingRefused) return null;
        return route.skips.stream().filter(node -> node.dimension == route.dimension() && node.skip == null)
            .max(Comparator.comparingDouble((HunterNode node) -> node.score / (1 + route.distance(HunterCell.key(node.chunkX, node.chunkZ))))
                .thenComparing(node -> node.id)).orElse(null);
    }

    CompletableFuture<Void> mark(HunterNode node, HunterNode.Skip status) {
        node.skip = status;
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
        HunterWindow window = projection.project(node).window();
        return route.crossings.stream().anyMatch(crossing ->
            crossing.from() == node.dimension.opposite() && window.contains(crossing.source().x(), crossing.source().z())
                || crossing.to() == node.dimension.opposite() && window.contains(crossing.destination().x(), crossing.destination().z()));
    }

    private boolean nearHub(HunterGrid grid, HunterNode node) {
        int radius = route.tuning().hubRadius();
        return grid.nodeIndex.query(node.chunkX - radius, node.chunkZ - radius, node.chunkX + radius, node.chunkZ + radius).stream()
            .anyMatch(hub -> hub.kind == HunterNode.Kind.HUB && Math.hypot(hub.x() - node.x(), hub.z() - node.z()) <= radius * 16.0);
    }
}
