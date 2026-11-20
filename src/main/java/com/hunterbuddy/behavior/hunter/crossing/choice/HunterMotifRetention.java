package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

final class HunterMotifRetention {
    private static final int MEMORY_LIMIT = 4096;
    private static final Set<HunterMotifRefusal> STABLE_REFUSALS = EnumSet.of(HunterMotifRefusal.HIGHWAY, HunterMotifRefusal.HUB, HunterMotifRefusal.OWN);
    private static final int SEED_RADIUS_MARGIN_CHUNKS = 2;
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterRoute route;
    private final HunterSkipMemory memory;
    private final HunterMotifRules rules;
    private final HunterMotifDetector detector;
    private final Map<Long, Integer> evaluated = new HashMap<>();
    private final Set<String> refusals = new HashSet<>();

    HunterMotifRetention(HunterRoute route, HunterSkipMemory memory, HunterMotifRules rules, HunterMotifDetector detector) {
        this.route = route;
        this.memory = memory;
        this.rules = rules;
        this.detector = detector;
    }

    void retain(HunterGrid grid) {
        long now = route.player().epochMs();
        if (evaluated.size() > MEMORY_LIMIT) evaluated.clear();
        if (refusals.size() > MEMORY_LIMIT) refusals.clear();
        for (long seed : seeds(grid, now)) retainAround(grid, HunterCell.x(seed), HunterCell.z(seed), now);
    }

    private Set<Long> seeds(HunterGrid grid, long now) {
        double reach = (route.navigation().vd() + rules.windowChunks() + SEED_RADIUS_MARGIN_CHUNKS) * BLOCKS_PER_CHUNK;
        Set<Long> seeds = new HashSet<>();
        for (HunterSignal signal : grid.signals(route.player().x(), route.player().z(), (int) reach, now, route.settings().signalPolicy())) {
            if (rules.relevant(signal.kind())) seeds.add(HunterCell.key(signal.chunkX(), signal.chunkZ()));
        }
        return seeds;
    }

    private void retainAround(HunterGrid grid, int chunkX, int chunkZ, long now) {
        List<HunterSignal> window = rules.window(grid, chunkX, chunkZ, now);
        long seed = HunterCell.key(chunkX, chunkZ);
        if (window.isEmpty() || unchanged(seed, rules.counts(window))) return;
        HunterMotif motif = HunterMotif.of(window, rules.counts(window));
        HunterNode node = motifNode(grid, motif, now);
        if (alreadyRetained(node)) { remember(seed, motif); return; }
        Optional<HunterMotifRefusal> refusal = detector.refusal(motif, node, scene(grid));
        if (refusal.isPresent()) refuse(refusal.get(), node, motif, seed);
        else { retainNode(grid, node, motif); remember(seed, motif); }
    }

    private boolean unchanged(long seed, Map<HunterSignal.Kind, Long> counts) {
        return Objects.equals(evaluated.get(seed), counts.hashCode());
    }

    private void remember(long seed, HunterMotif motif) { evaluated.put(seed, motif.counts().hashCode()); }

    private void refuse(HunterMotifRefusal reason, HunterNode node, HunterMotif motif, long seed) {
        if (refusals.add(node.id() + ":" + reason)) route.runtime().log("SIGNAL_STOP_REFUSED reason=" + reason + " node=" + node.id() + " reasons=" + motif.describe());
        if (STABLE_REFUSALS.contains(reason)) remember(seed, motif);
    }

    private HunterNode motifNode(HunterGrid grid, HunterMotif motif, long now) {
        return new HunterNode(route.session().dimension(), motif.centerX(), motif.centerZ(), HunterNode.Kind.STOP, HunterNode.Square.SIGNAL_MOTIF, 0,
            route.navigation().era(grid, route.session().dimension(), motif.centerX(), motif.centerZ()), List.of(), now);
    }

    private boolean alreadyRetained(HunterNode node) {
        int radius = route.settings().integer("motif-window-chunks");
        return route.skipMemory().skipsStream().anyMatch(known -> motifWithin(known, node, radius));
    }

    private boolean motifWithin(HunterNode known, HunterNode node, int radius) {
        return known.dimension() == node.dimension() && known.square() == HunterNode.Square.SIGNAL_MOTIF
            && Math.max(Math.abs(known.chunkX() - node.chunkX()), Math.abs(known.chunkZ() - node.chunkZ())) <= radius;
    }

    private HunterMotifScene scene(HunterGrid grid) {
        return new HunterMotifScene(grid, route.navigation(), route.passageZones().crossings(), dimension -> route.runtime().regions().grid(dimension));
    }

    private void retainNode(HunterGrid grid, HunterNode node, HunterMotif motif) {
        HunterNode stored = grid.nodes().getOrDefault(node.id(), node);
        stored.noteInspected(true);
        if (memory.oppositeCrossing(stored)) stored.noteSkip(HunterNode.Skip.EXPLORED);
        if (stored == node) grid.putNode(stored);
        grid.touch(node.chunkX(), node.chunkZ());
        route.skipMemory().retainSkip(stored.snapshot());
        route.runtime().log("SIGNAL_STOP_RETAINED kind=" + stored.kind() + " node=" + stored.id() + " dim=" + stored.dimension() + " reasons=" + motif.describe());
    }
}
