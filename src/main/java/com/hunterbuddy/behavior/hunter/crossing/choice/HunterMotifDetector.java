package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalExclusion;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterHubProximity;
import java.util.List;
import java.util.Optional;

public final class HunterMotifDetector {
    private static final int OVERWORLD_SEPARATION_SCALE = 8;
    private final HunterSettings settings;
    private final HunterHighways highways;
    private final HunterMotifRules rules;
    private final HunterPortalExclusion exclusion;
    private final HunterHubProximity hubs;

    public HunterMotifDetector(HunterSettings settings, HunterHighways highways, HunterMotifRules rules, HunterPortalExclusion exclusion) {
        this.settings = settings;
        this.highways = highways;
        this.rules = rules;
        this.exclusion = exclusion;
        hubs = new HunterHubProximity();
    }

    public Optional<HunterMotifRefusal> refusal(HunterMotif motif, HunterNode node, HunterMotifScene scene) {
        for (HunterMotifRefusal reason : HunterMotifRefusal.values()) {
            if (applies(reason, motif, node, scene)) return Optional.of(reason);
        }
        return Optional.empty();
    }

    private boolean applies(HunterMotifRefusal reason, HunterMotif motif, HunterNode node, HunterMotifScene scene) {
        return switch (reason) {
            case OFF_TRAIL -> !scene.navigation().allowed(scene.grid(), node.dimension(), node.chunkX(), node.chunkZ());
            case HIGHWAY -> highways.distance(node.dimension(), node.x(), node.z()) <= settings.decimal("highway-tolerance");
            case HUB -> hubs.near(scene.grid(), node, settings.integer("hub-radius"));
            case OWN -> ownPortalNear(node, scene) || explored(node, scene);
            case KNOWN_PORTAL_NEAR -> exclusion.excluded(node, scene.grids());
            case TOO_CLOSE -> tooClose(node, scene.crossings());
            case NOT_STRONG_NOR_CUMULATED -> !strongOrCumulated(motif, scene);
        };
    }

    private boolean strongOrCumulated(HunterMotif motif, HunterMotifScene scene) {
        return rules.strongAlone(motif.counts()) || rules.cumulated(motif.window(), scene.grid().census());
    }

    private boolean ownPortalNear(HunterNode node, HunterMotifScene scene) { return exclusion.ownNear(node, scene.grids()); }

    private boolean explored(HunterNode node, HunterMotifScene scene) {
        HunterNode known = scene.grid().nodes().get(node.id());
        return known != null && known.skip() != null;
    }

    private boolean tooClose(HunterNode node, List<HunterCrossing> crossings) {
        double separation = settings.integer("motif-min-separation-blocks") * (node.dimension() == HunterDimension.NETHER ? 1 : OVERWORLD_SEPARATION_SCALE);
        return crossings.stream().anyMatch(crossing -> crossedNear(node, crossing, separation));
    }

    private boolean crossedNear(HunterNode node, HunterCrossing crossing, double separation) {
        return within(node, crossing.from() == node.dimension() ? crossing.source() : null, separation)
            || within(node, crossing.to() == node.dimension() ? crossing.destination() : null, separation);
    }

    private boolean within(HunterNode node, HunterCheckPoint point, double separation) {
        return point != null && Math.hypot(point.x() - node.x(), point.z() - node.z()) < separation;
    }
}
