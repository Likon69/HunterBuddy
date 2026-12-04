package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class HunterEndRetention {
    private final Supplier<List<HunterNode>> skips;
    private final Consumer<HunterNode> retain;
    private final HunterPassageZones passageZones;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterPlayerView player;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;

    HunterEndRetention(Supplier<List<HunterNode>> skips, Consumer<HunterNode> retain, HunterPassageZones passageZones, HunterNavigation navigation,
                       HunterRouteSession session, HunterPlayerView player, HunterRunState runState, HunterRouteRuntime runtime) {
        this.skips = skips;
        this.retain = retain;
        this.passageZones = passageZones;
        this.navigation = navigation;
        this.session = session;
        this.player = player;
        this.runState = runState;
        this.runtime = runtime;
    }

    public boolean retain(long cell, ChunkEra era, List<String> segments, boolean late, String endReason) {
        HunterCrossing crossing = passageZones.openCrossing();
        if (crossing != null && Math.hypot(HunterCell.x(cell) + .5 - crossing.destination().x() / 16,
            HunterCell.z(cell) + .5 - crossing.destination().z() / 16) < navigation.vd()) return false;
        HunterNode known = skips.get().stream().filter(node -> node.dimension() == session.dimension() && node.kind() == HunterNode.Kind.END
            && Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)) < navigation.vd()).findFirst().orElse(null);
        if (known != null) {
            boolean changed = known.late() && !late;
            if (changed) {
                known.noteLate(false);
                HunterGrid grid = runtime.regions().grid(known.dimension());
                HunterNode current = grid == null ? null : grid.nodes().get(known.id());
                if (current != null) {
                    current.noteLate(false);
                    grid.touch(current.chunkX(), current.chunkZ());
                }
            }
            if (known.skip() == null && !known.late()) runState.noteEndCandidate(HunterSkipMemory.identity(known));
            else if (HunterSkipMemory.identity(known).equals(runState.endCandidate())) runState.noteEndCandidate("");
            if (changed) runtime.log("SKIP_RETAINED kind=END late=" + known.late() + " node=" + known.id() + " dim=" + known.dimension() + " end=" + endReason);
            return true;
        }
        HunterNode node = new HunterNode(session.dimension(), HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.END,
            HunterNode.Square.NONE, 0, era, segments, player.epochMs());
        node.noteLate(late);
        HunterGrid grid = runtime.regions().grid();
        if (grid != null) grid.putNode(node);
        retain.accept(node.snapshot());
        if (!late) runState.noteEndCandidate(HunterSkipMemory.identity(node));
        runtime.log("SKIP_RETAINED kind=END late=" + late + " node=" + node.id() + " dim=" + node.dimension() + " end=" + endReason);
        return true;
    }

    public void confirm(long cell, boolean lost) {
        for (HunterNode node : skips.get()) {
            if (node.dimension() != session.dimension() || node.kind() != HunterNode.Kind.END
                || Math.hypot(node.chunkX() - HunterCell.x(cell), node.chunkZ() - HunterCell.z(cell)) >= navigation.vd()) continue;
            node.noteConfirmedEnd(true);
            if (lost) node.noteLostEnd(true);
            HunterGrid grid = runtime.regions().grid(node.dimension());
            HunterNode current = grid == null ? null : grid.nodes().get(node.id());
            if (current != null) { current.noteConfirmedEnd(true); if (lost) current.noteLostEnd(true); grid.touch(current.chunkX(), current.chunkZ()); }
        }
    }
}
