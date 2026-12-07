package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.function.BooleanSupplier;

final class HunterCrossingEligibility {
    record Verdict(boolean eligible, String reason) {}

    private final BooleanSupplier trailExhausted;

    HunterCrossingEligibility(BooleanSupplier trailExhausted) { this.trailExhausted = trailExhausted; }

    Verdict of(HunterNode node) {
        HunterCrossingZone.Mode mode = HunterCrossingZone.mode(node.dimension(), (int) node.x(), (int) node.z());
        return switch (mode) {
            case NETHER_SIGNS -> new Verdict(true, "nether-below-limit");
            case DEEP_NETHER -> new Verdict(false, "deep-nether-no-portal");
            case OVERWORLD_TRAIL_END -> overworld(node);
        };
    }

    private Verdict overworld(HunterNode node) {
        if (node.user()) return new Verdict(true, "user-order");
        if (!existingPortal(node)) return new Verdict(false, "overworld-needs-existing-portal");
        if (!trailExhausted.getAsBoolean()) return new Verdict(false, "overworld-trail-not-exhausted");
        return new Verdict(true, "overworld-portal-at-trail-end");
    }

    private static boolean existingPortal(HunterNode node) {
        return node.square() == HunterNode.Square.SEEN_PORTAL || node.square() == HunterNode.Square.OWN_PORTAL;
    }
}
