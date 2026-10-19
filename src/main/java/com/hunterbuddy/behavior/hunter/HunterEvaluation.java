package com.hunterbuddy.behavior.hunter;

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
    private final HunterPresence presence;
    private final HunterShadows shadows;
    private final HunterScorer scorer = new HunterScorer();
    private final HunterDecision decision = new HunterDecision();
    private final HunterRadiusEstimate estimates = new HunterRadiusEstimate();
    private long lastDecision;
    private String latest = "OBSERVE: waiting for topology";
    private List<String> latestReasons = List.of();
    private List<HunterRadiusEstimate.Estimate> radiusEstimates = List.of();

    public HunterEvaluation(MinecraftClient client, HunterSettings settings, Consumer<String> log, Consumer<String> announce,
                            HunterWorldSession world, HunterRegionMemory regions, HunterPresence presence) {
        this.client = client;
        this.settings = settings;
        this.log = log;
        this.announce = announce;
        this.world = world;
        this.regions = regions;
        this.presence = presence;
        shadows = new HunterShadows(log);
    }

    public boolean due(long tick) { return tick - lastDecision >= 20; }
    public String latest() { return latest; }
    public List<String> latestReasons() { return latestReasons; }
    public List<HunterRadiusEstimate.Estimate> radiusEstimates() { return radiusEstimates; }

    public void evaluate(long tick) {
        lastDecision = tick;
        Map<HunterDimension, HunterGrid> grids = regions.memory().server(world.server());
        HunterTuning tuning = settings.tuning();
        long now = System.currentTimeMillis();
        HunterNode displayed = null;
        for (var entry : grids.entrySet()) {
            HunterGrid grid = entry.getValue();
            Set<String> selected = new LinkedHashSet<>(grid.changedNodes);
            if (entry.getKey() == world.dimension()) {
                int x = client.player.getChunkPos().x;
                int z = client.player.getChunkPos().z;
                grid.nodeIndex.query(x - 16, z - 16, x + 16, z + 16).stream()
                    .sorted(java.util.Comparator.comparingLong(node -> node.evaluatedAt)).forEach(node -> selected.add(node.id));
            }
            int count = 0;
            for (String id : selected) {
                if (count++ >= settings.integer("node-budget")) break;
                grid.changedNodes.remove(id);
                HunterNode node = grid.nodes.get(id);
                if (node == null) continue;
                node.evaluatedAt = now;
                shadows.update(node, grids);
                scorer.score(node, grids, tuning, settings.signalPolicy(), now);
                decision.decide(node, grids, client.player.getX(), client.player.getZ(), world.dimension(), tuning, settings.signalPolicy(), now);
                if (node.decision.equals("WOULD_CHECK") && presence.blocksCheck(now)) {
                    node.decision = "OBSERVE";
                    node.reasons.add("NEARBY_PLAYER_COOLDOWN_NO_CHECK");
                }
                if (node.dimension == world.dimension() && (displayed == null || node.score > displayed.score)) displayed = node;
                String signature = node.decisionSignature();
                if (node.announced.equals(signature)) continue;
                node.announced = signature;
                grid.touch(node.chunkX, node.chunkZ);
                String message = String.format(Locale.ROOT, "HunterBot %s dim=%s node=%s @ %.0f,%.0f score=%.2f reasons=%s",
                    node.decision, node.dimension, node.id, node.x(), node.z(), node.score, node.reasons);
                log.accept(message);
                if (settings.announcements()) announce.accept(message);
            }
        }
        if (displayed != null) {
            latest = displayed.decision + " " + displayed.kind + " score=" + String.format(Locale.ROOT, "%.2f", displayed.score);
            latestReasons = List.copyOf(displayed.reasons);
        }
        radiusEstimates = estimates.of(grids.get(world.dimension()).squareCounts, tuning.squareSides(), settings.integer("radius-samples"));
    }
}
