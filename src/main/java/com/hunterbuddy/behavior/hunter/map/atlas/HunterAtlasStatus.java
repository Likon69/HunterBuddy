package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterTurnBacks;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.MinecraftClient;

public final class HunterAtlasStatus {
    private static final int PUBLISH_TICKS = 20;
    private static final String PORTAL_CROSSING = "crossing in progress";
    private static final String PORTAL_REFUSED = "refused";
    private static final String PORTAL_NONE = "none";
    private static final String NO_WAITING = "";
    private final HunterWorldSession world;
    private final HunterRoute route;
    private final long tick;

    private HunterAtlasStatus(HunterWorldSession world, HunterRoute route, long tick) {
        this.world = world;
        this.route = route;
        this.tick = tick;
    }

    public static void publishAll(HunterWorldSession world, HunterRegionMemory regions, HunterRoute route, long tick) {
        if (route == null || tick % PUBLISH_TICKS != 0) return;
        HunterAtlasStatus status = new HunterAtlasStatus(world, route, tick);
        for (HunterDimension dimension : HunterDimension.values()) status.publish(regions.grid(dimension), dimension);
    }

    private void publish(HunterGrid grid, HunterDimension dimension) {
        if (grid == null) return;
        HunterAtlas map = HunterAtlasMaps.atlas(world.server(), dimension);
        boolean botHere = dimension == world.dimension();
        map.fates(fates(grid, dimension));
        map.activity(botHere ? activity() : HunterAtlasData.Activity.elsewhere(world.dimension().name()));
        map.returnPath(botHere ? route.pilot().returnPath() : List.of());
        publishExits(map, grid, dimension);
        publishFound(map, dimension);
        publishTurnBacks(map, dimension);
        publishNodes(map, grid, dimension);
        if (botHere) publishEnd(map);
    }

    private void publishFound(HunterAtlas map, HunterDimension dimension) {
        for (HunterFoundSite site : route.runtime().found().reported()) {
            if (site.dimension() != dimension) continue;
            String id = "found:" + site.waypoint();
            String seed = route.runtime().found().seed(site);
            map.mark(new HunterAtlasData.Mark(id, HunterAtlasData.Marker.BASE, HunterCell.key(Math.floorDiv((int) Math.round(site.x()), 16),
                Math.floorDiv((int) Math.round(site.z()), 16))));
            map.note(id, site.kind() + " | " + site.evidenceText() + (seed.isEmpty() ? "" : " | seed=" + seed));
        }
    }

    private void publishTurnBacks(HunterAtlas map, HunterDimension dimension) {
        for (HunterTurnBacks.Turn turn : route.pilot().turnBacks().all()) {
            if (turn.dimension() != dimension) continue;
            map.mark(new HunterAtlasData.Mark(turn.id(), HunterAtlasData.Marker.TURN_BACK, turn.cell()));
            map.note(turn.id(), turn.time() + " | " + turn.reason());
        }
    }

    private void publishNodes(HunterAtlas map, HunterGrid grid, HunterDimension dimension) {
        for (HunterNode node : grid.nodes().values()) if (node.score() > 0) map.note(node.id(), describe(node, route.skipMemory().activityReason(node)));
    }

    private static String describe(HunterNode node, String reason) {
        String what = node.kind() == HunterNode.Kind.SQUARE ? "Portal square " + node.side() + "x" + node.side() : node.kind().name();
        return what + " | decision " + node.decision() + (reason == null ? "" : " | " + reason);
    }

    private void publishExits(HunterAtlas map, HunterGrid grid, HunterDimension dimension) {
        Map<String, HunterExit> registered = new HashMap<>();
        for (HunterExit exit : route.pilot().exitState()) if (exit.dimension() == dimension) registered.put(HunterAtlas.EXIT_PREFIX + exit.id(), exit);
        for (HunterAtlasData.Mark mark : map.marks(HunterAtlasData.Marker.FRONTIER)) {
            if (!mark.id().startsWith(HunterAtlas.EXIT_PREFIX)) continue;
            HunterExit exit = registered.get(mark.id());
            boolean settled = exit == null ? grid.trailMap().followed(mark.cell(), grid.trailMap().width()) : !exit.open() || exit.entry() != mark.cell();
            if (settled) map.unmark(mark);
        }
        for (var entry : registered.entrySet()) {
            if (entry.getValue().open()) map.mark(new HunterAtlasData.Mark(entry.getKey(), HunterAtlasData.Marker.FRONTIER, entry.getValue().entry()));
        }
    }

    private void publishEnd(HunterAtlas map) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        map.closedEnd(route.trailObservation().nativeEndConfirmed(), HunterCell.key(client.player.getChunkPos().x, client.player.getChunkPos().z));
    }

    private HunterAtlasData.Fates fates(HunterGrid grid, HunterDimension dimension) {
        Set<String> parked = new HashSet<>();
        Set<String> ended = new HashSet<>();
        for (HunterTrailMap.Branch branch : grid.trailMap().branches()) {
            List<String> ids = ledgerIds(grid, branch.id());
            if (ids.stream().anyMatch(route.choice().ledger()::parked)) parked.add(branch.id());
            if (ids.stream().anyMatch(id -> route.choice().ledger().ended(dimension, id))) ended.add(branch.id());
        }
        return new HunterAtlasData.Fates(parked, ended);
    }

    private static List<String> ledgerIds(HunterGrid grid, String branch) {
        List<String> ids = new ArrayList<>(List.of(branch, branch + ":A", branch + ":B"));
        for (HunterFrontier frontier : grid.frontier().values()) if (frontier.segment().equals(branch)) ids.add(frontier.id());
        return ids;
    }

    private HunterAtlasData.Activity activity() {
        String waiting = Objects.toString(route.runState().waiting(tick), NO_WAITING);
        return new HunterAtlasData.Activity(world.dimension().name(), route.branch().stage(), waiting, target(), route.search().active(), portal(),
            route.settings().integer("branch-request-ticks"));
    }

    private String target() {
        if (route.branch().frontier() == null) return null;
        return route.branch().frontier().segment().isEmpty() ? route.branch().frontier().id() : route.branch().frontier().segment();
    }

    private String portal() {
        if (route.crossingRun().skip() != null) return PORTAL_CROSSING;
        return route.crossingRun().crossingHold().crossingRefused() ? PORTAL_REFUSED : PORTAL_NONE;
    }
}
