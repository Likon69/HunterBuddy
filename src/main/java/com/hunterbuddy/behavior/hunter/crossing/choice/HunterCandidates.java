package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTrailCensus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

public final class HunterCandidates {
    private static final int TOPOLOGY_REACH_CHUNKS = 2;
    private static final double SOFT_PUBLIC_FACTOR = 2;
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterSettings settings;
    private final HunterHighways highways;
    private final HunterMotifRules rules;
    private final Function<HunterDimension, HunterGrid> grids;

    public HunterCandidates(HunterSettings settings, HunterHighways highways, HunterMotifRules rules, Function<HunterDimension, HunterGrid> grids) {
        this.settings = settings;
        this.highways = highways;
        this.rules = rules;
        this.grids = grids;
    }

    public HunterCandidate of(HunterNode node, double detourChunks, long now) {
        HunterGrid grid = grids.apply(node.dimension());
        Set<HunterSignal.Kind> kinds = rules.valueKinds(rules.window(grid, node.dimension(), node.chunkX(), node.chunkZ(), now), grid.census());
        List<String> classes = new ArrayList<>(kinds.stream().map(Enum::name).sorted().toList());
        if (topologyStop(node, grid)) classes.add(HunterPriors.TOPOLOGY_STOP);
        squareClass(node).ifPresent(classes::add);
        return new HunterCandidate(node, new HunterCandidate.Evidence(classes, rarity(kinds, grid.census())), detourChunks, softPublic(node, grid));
    }

    private Map<String, Double> rarity(Set<HunterSignal.Kind> kinds, HunterTrailCensus census) {
        Map<String, Double> rarity = new HashMap<>();
        kinds.forEach(kind -> rarity.put(kind.name(), census.fraction(kind)));
        return rarity;
    }

    private boolean topologyStop(HunterNode node, HunterGrid grid) {
        return loopStopNear(node, node) || grid.nodeIndex().query(node.chunkX() - TOPOLOGY_REACH_CHUNKS, node.chunkZ() - TOPOLOGY_REACH_CHUNKS,
            node.chunkX() + TOPOLOGY_REACH_CHUNKS, node.chunkZ() + TOPOLOGY_REACH_CHUNKS).stream().anyMatch(other -> loopStopNear(other, node));
    }

    private boolean loopStopNear(HunterNode other, HunterNode node) {
        return other.kind() == HunterNode.Kind.STOP && other.square() == HunterNode.Square.NONE
            && Math.hypot(other.chunkX() - node.chunkX(), other.chunkZ() - node.chunkZ()) <= TOPOLOGY_REACH_CHUNKS;
    }

    private Optional<String> squareClass(HunterNode node) {
        if (node.kind() != HunterNode.Kind.SQUARE) return Optional.empty();
        if (linked(node)) return Optional.of(HunterPriors.SQUARE_LINKED);
        return Optional.of(switch (node.square()) {
            case SQUARE_PORTAL_112 -> HunterPriors.SQUARE_112;
            case SQUARE_PORTAL_MODERN -> HunterPriors.SQUARE_MODERN;
            default -> HunterPriors.SQUARE_PASSAGE;
        });
    }

    private boolean linked(HunterNode node) {
        if (node.shadow() == null || node.square() == HunterNode.Square.SQUARE_PASSAGE_MODERN) return false;
        HunterGrid other = grids.apply(node.shadow().dimension());
        HunterNode linked = other == null ? null : other.nodes().get(node.shadow().linkedNode());
        return linked != null && (linked.kind() == HunterNode.Kind.END
            || Set.of(HunterNode.Square.SQUARE_PORTAL_112, HunterNode.Square.SQUARE_PORTAL_MODERN).contains(linked.square()));
    }

    private boolean softPublic(HunterNode node, HunterGrid grid) {
        double tolerance = settings.decimal("highway-tolerance");
        int hub = (int) (settings.integer("hub-radius") * SOFT_PUBLIC_FACTOR);
        return highways.distance(node.dimension(), node.x(), node.z()) <= tolerance * SOFT_PUBLIC_FACTOR
            || grid.nodeIndex().query(node.chunkX() - hub, node.chunkZ() - hub, node.chunkX() + hub, node.chunkZ() + hub).stream()
                .anyMatch(other -> hubWithin(other, node, hub * BLOCKS_PER_CHUNK));
    }

    private boolean hubWithin(HunterNode other, HunterNode node, double blocks) {
        return other.kind() == HunterNode.Kind.HUB && Math.hypot(other.x() - node.x(), other.z() - node.z()) <= blocks;
    }
}
