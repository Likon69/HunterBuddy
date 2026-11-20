package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalExclusion;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterShadows;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterRadiusEstimate;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;


public final class HunterEvaluation {
    private final MinecraftClient client;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final Consumer<String> announce;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterShadows shadows;
    private final HunterScorer scorer = new HunterScorer();
    private final HunterDecision decision;
    private HunterRoute route;
    private final HunterRadiusEstimate estimates = new HunterRadiusEstimate();
    private long lastDecision;
    private String latest = "OBSERVE: waiting for topology";
    private List<HunterRadiusEstimate.Estimate> radiusEstimates = List.of();

    public HunterEvaluation(MinecraftClient client, HunterSettings settings, Consumer<String> log, Consumer<String> announce,
                            HunterWorldSession world, HunterRegionMemory regions) {
        this.client = client;
        this.settings = settings;
        this.log = log;
        this.announce = announce;
        this.world = world;
        this.regions = regions;
        shadows = new HunterShadows(log);
        HunterHighways highways = new HunterHighways();
        decision = new HunterDecision(highways, new HunterPortalExclusion());
    }

    public void route(HunterRoute route) { this.route = route; }
    public HunterRoute mcpRoute() { return route; }

    private HunterNode retained(HunterNode node) {
        return route == null ? null : route.skipMemory().retained(node);
    }

    public boolean due(long tick) { return tick - lastDecision >= 20; }
    public String latest() { return latest; }
    public List<HunterRadiusEstimate.Estimate> radiusEstimates() { return radiusEstimates; }

    public void evaluate(long tick) {
        lastDecision = tick;
        Map<HunterDimension, HunterGrid> grids = regions.memory().server(world.server());
        HunterTuning tuning = settings.tuning();
        long now = System.currentTimeMillis();
        HunterNode displayed = null;
        for (var entry : grids.entrySet()) {
            HunterGrid grid = entry.getValue();
            if (entry.getKey() == world.dimension()) new HunterPortalFrames(new WorldReader(client), message -> log.accept("HunterBot " + message),
                route == null ? null : route.ownPortals().userPortals()).refresh(grid);
            Set<String> selected = new LinkedHashSet<>(grid.changedNodes());
            if (entry.getKey() == world.dimension()) {
                int x = client.player.getChunkPos().x;
                int z = client.player.getChunkPos().z;
                grid.nodeIndex().query(x - 16, z - 16, x + 16, z + 16).stream()
                    .sorted(java.util.Comparator.comparingLong(node -> node.evaluation().evaluatedAt())).forEach(node -> selected.add(node.id()));
            }
            int count = 0;
            for (String id : selected) {
                HunterNode node = grid.nodes().get(id);
                if (node == null || node.square() == HunterNode.Square.SEEN_PORTAL && (route == null || !route.skipMemory().usableSeenNode(node))) {
                    grid.acknowledgeNodeChange(id);
                    continue;
                }
                if (count++ >= settings.integer("node-budget")) break;
                grid.acknowledgeNodeChange(id);
                node.evaluation().noteEvaluatedAt(now);
                shadows.update(node, grids);
                scorer.score(node, grids, tuning, settings.signalPolicy(), now);
                decision.decide(node, grids, tuning, retained(node));
                if (node.dimension() == world.dimension() && (displayed == null || node.score() > displayed.score())) displayed = node;
                String signature = node.decisionSignature();
                if (node.announced().equals(signature)) continue;
                node.noteAnnouncement(signature);
                grid.touch(node.chunkX(), node.chunkZ());
                String message = String.format(Locale.ROOT, "HunterBot %s dim=%s node=%s @ %.0f,%.0f score=%.2f reasons=%s",
                    node.decision(), node.dimension(), node.id(), node.x(), node.z(), node.score(), node.reasons());
                log.accept(message);
                if (settings.announcements()) announce.accept(message);
            }
        }
        if (displayed != null) {
            latest = displayed.decision() + " " + displayed.kind() + " score=" + String.format(Locale.ROOT, "%.2f", displayed.score());
        }
        radiusEstimates = estimates.of(grids.get(world.dimension()).squareCounts(), tuning.squareSides(), settings.integer("radius-samples"));
    }
}
