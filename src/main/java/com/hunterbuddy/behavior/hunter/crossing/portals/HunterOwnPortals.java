package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class HunterOwnPortals {
    private final HunterBranchChoice choice;
    private final HunterSkipMemory skipMemory;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;
    private final HunterUserPortals userPortals;




    boolean otherDimensionBranchesOpen() { return this.choice.ledger().parkedOutside(this.session.dimension()) > 0; }

    public HunterPortal nearestUnused() {
        HunterPortal nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Reach reach : unusedReaches()) {
            if (reach.length() < best) { best = reach.length(); nearest = reach.portal(); }
        }
        return nearest;
    }

    public void noteOwnPortalFieldPending() {
        if (unusedReaches().stream().anyMatch(reach -> Double.isNaN(reach.length()))) this.choice.markFieldPending();
    }

    private List<Reach> unusedReaches() {
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null || !otherDimensionBranchesOpen()) return List.of();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<Reach> reaches = new ArrayList<>();
        for (HunterPortal portal : this.userPortals.returnable(this.session.dimension(), grid.portals().values()).stream()
            .sorted(Comparator.comparing(HunterPortal::id)).toList()) {
            if (queued(portal) || deepNether(portal)) continue;
            reaches.add(new Reach(portal, this.navigation.travelDistance(grid, this.player.feet().getX() / 16.0, this.player.feet().getZ() / 16.0, key(portal), cells)));
        }
        return reaches;
    }

    public HunterNode queue(HunterPortal portal) {
        HunterGrid grid = this.runtime.regions().grid();
        HunterNode node = node(portal);
        node.noteInspected(true);
        HunterNode stored = grid.nodes().getOrDefault(node.id(), node);
        stored.noteQueuedAt(this.runState.clockTick());
        if (stored == node) grid.putNode(stored);
        grid.touch(node.chunkX(), node.chunkZ());
        this.skipMemory.retainSkip(stored.snapshot());
        this.runtime.log("OWN_PORTAL_QUEUED portal=" + portal.id() + " node=" + node.id() + " dim=" + this.session.dimension()
            + " otherDimensionBranches=" + this.choice.ledger().parkedOutside(this.session.dimension()));
        return stored;
    }

    private boolean deepNether(HunterPortal portal) {
        return HunterCrossingZone.mode(this.session.dimension(), (int) Math.floor(portal.x()), (int) Math.floor(portal.z())) == HunterCrossingZone.Mode.DEEP_NETHER;
    }

    private boolean queued(HunterPortal portal) {
        HunterNode latest = latest(portal);
        return latest != null && !(latest.skip() == HunterNode.Skip.EXPLORED && this.choice.ledger().parkedAfter(this.session.dimension(), latest.queuedAt()));
    }

    private HunterNode latest(HunterPortal portal) {
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        return this.skipMemory.skipsStream().filter(known -> known.dimension() == this.session.dimension() && known.square() == HunterNode.Square.OWN_PORTAL
            && known.chunkX() == x && known.chunkZ() == z).max(Comparator.comparingInt(known -> known.side())).orElse(null);
    }

    private HunterNode node(HunterPortal portal) {
        int x = (int) Math.floor(portal.x() / 16);
        int z = (int) Math.floor(portal.z() / 16);
        HunterNode latest = latest(portal);
        HunterGrid grid = this.runtime.regions().grid();
        return new HunterNode(this.session.dimension(), x, z, HunterNode.Kind.STOP, HunterNode.Square.OWN_PORTAL, latest == null ? 0 : latest.side() + 1,
            this.navigation.era(grid, this.session.dimension(), x, z), List.of(), this.player.epochMs());
    }

    private static long key(HunterPortal portal) { return HunterCell.key((int) Math.floor(portal.x() / 16), (int) Math.floor(portal.z() / 16)); }

    private record Reach(HunterPortal portal, double length) {}

    public HunterUserPortals userPortals() { return userPortals; }


    public HunterOwnPortals(HunterBranchChoice choice, HunterSkipMemory skipMemory, HunterRouteSession session, HunterNavigation navigation, HunterPlayerView player, HunterRunState runState, HunterRouteRuntime runtime, HunterUserPortals userPortals) {
        this.choice = choice;
        this.skipMemory = skipMemory;
        this.session = session;
        this.navigation = navigation;
        this.player = player;
        this.runState = runState;
        this.runtime = runtime;
        this.userPortals = userPortals;
    }

}
