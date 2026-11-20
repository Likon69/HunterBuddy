package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class HunterOwnPortals {
    private HunterUserPortals userPortals;

    private final HunterRoute route;

    public HunterOwnPortals(HunterRoute route) { this.route = route; }

    boolean otherDimensionBranchesOpen() { return route.choice().ledger().parkedOutside(route.session().dimension()) > 0; }

    public HunterPortal nearestUnused() {
        HunterPortal nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Reach reach : unusedReaches()) {
            if (reach.length() < best) { best = reach.length(); nearest = reach.portal(); }
        }
        return nearest;
    }

    public void noteOwnPortalFieldPending() {
        if (unusedReaches().stream().anyMatch(reach -> Double.isNaN(reach.length()))) route.choice().markFieldPending();
    }

    private List<Reach> unusedReaches() {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null || !otherDimensionBranchesOpen()) return List.of();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<Reach> reaches = new ArrayList<>();
        for (HunterPortal portal : this.userPortals.returnable(route.session().dimension(), grid.portals().values()).stream()
            .sorted(Comparator.comparing(HunterPortal::id)).toList()) {
            if (queued(portal) || deepNether(portal)) continue;
            reaches.add(new Reach(portal, route.navigation().travelDistance(grid, route.player().feet().getX() / 16.0, route.player().feet().getZ() / 16.0, key(portal), cells)));
        }
        return reaches;
    }

    public HunterNode queue(HunterPortal portal) {
        HunterGrid grid = route.runtime().regions().grid();
        HunterNode node = node(portal);
        node.noteInspected(true);
        HunterNode stored = grid.nodes().getOrDefault(node.id(), node);
        stored.noteQueuedAt(route.runState().clockTick());
        if (stored == node) grid.putNode(stored);
        grid.touch(node.chunkX(), node.chunkZ());
        route.skipMemory().retainSkip(stored.snapshot());
        route.runtime().log("OWN_PORTAL_QUEUED portal=" + portal.id() + " node=" + node.id() + " dim=" + route.session().dimension()
            + " otherDimensionBranches=" + route.choice().ledger().parkedOutside(route.session().dimension()));
        return stored;
    }

    private boolean deepNether(HunterPortal portal) {
        return HunterCrossingZone.mode(route.session().dimension(), (int) Math.floor(portal.x()), (int) Math.floor(portal.z())) == HunterCrossingZone.Mode.DEEP_NETHER;
    }

    private boolean queued(HunterPortal portal) {
        HunterNode latest = latest(portal);
        return latest != null && !(latest.skip() == HunterNode.Skip.EXPLORED && route.choice().ledger().parkedAfter(route.session().dimension(), latest.queuedAt()));
    }

    private HunterNode latest(HunterPortal portal) {
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        return route.skipMemory().skipsStream().filter(known -> known.dimension() == route.session().dimension() && known.square() == HunterNode.Square.OWN_PORTAL
            && known.chunkX() == x && known.chunkZ() == z).max(Comparator.comparingInt(known -> known.side())).orElse(null);
    }

    private HunterNode node(HunterPortal portal) {
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        HunterNode latest = latest(portal);
        HunterGrid grid = route.runtime().regions().grid();
        return new HunterNode(route.session().dimension(), x, z, HunterNode.Kind.STOP, HunterNode.Square.OWN_PORTAL, latest == null ? 0 : latest.side() + 1,
            route.navigation().era(grid, route.session().dimension(), x, z), List.of(), route.player().epochMs());
    }

    private static long key(HunterPortal portal) { return HunterCell.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16)); }

    private record Reach(HunterPortal portal, double length) {}

    public HunterUserPortals userPortals() { return userPortals; }

    public void initializeUserPortals(HunterUserPortals value) { userPortals = value; }
}
