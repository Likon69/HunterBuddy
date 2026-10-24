package com.hunterbuddy.behavior.hunter;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.Comparator;
import java.util.List;

final class HunterOwnPortals {
    private final HunterRoute route;

    HunterOwnPortals(HunterRoute route) { this.route = route; }

    boolean otherDimensionBranchesOpen() { return route.ledger.parkedOutside(route.dimension()) > 0; }

    HunterPortal nearestUnused() {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || !otherDimensionBranchesOpen()) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        HunterPortal nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (HunterPortal portal : grid.portals.values().stream().filter(known -> known.source() == HunterPortal.Source.OWN)
            .sorted(Comparator.comparing(HunterPortal::id)).toList()) {
            if (queued(portal)) continue;
            double length = route.travelDistance(grid, route.player.feet().getX() / 16.0, route.player.feet().getZ() / 16.0, key(portal), cells);
            if (Double.isNaN(length)) { route.fieldPending = true; continue; }
            if (length < best) { best = length; nearest = portal; }
        }
        return nearest;
    }

    HunterNode queue(HunterPortal portal) {
        HunterGrid grid = route.runtime.regions().grid();
        HunterNode node = node(portal);
        node.inspected = true;
        HunterNode stored = grid.nodes.getOrDefault(node.id, node);
        if (stored == node) grid.putNode(stored);
        grid.touch(node.chunkX, node.chunkZ);
        route.skips.add(stored.snapshot());
        route.runtime.log("OWN_PORTAL_QUEUED portal=" + portal.id() + " node=" + node.id + " dim=" + route.dimension()
            + " otherDimensionBranches=" + route.ledger.parkedOutside(route.dimension()));
        return stored;
    }

    private boolean queued(HunterPortal portal) {
        String id = node(portal).id;
        return route.skips.stream().anyMatch(known -> known.dimension == route.dimension() && known.id.equals(id));
    }

    private HunterNode node(HunterPortal portal) {
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        HunterGrid grid = route.runtime.regions().grid();
        return new HunterNode(route.dimension(), x, z, HunterNode.Kind.STOP, HunterNode.Square.OWN_PORTAL, 0,
            route.navigation.era(grid, route.dimension(), x, z), List.of(), route.player.epochMs());
    }

    private static long key(HunterPortal portal) { return HunterCell.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16)); }
}
