package com.hunterbuddy.behavior.hunter.crossing.choice;

import static com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory.identity;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.HashMap;
import java.util.Map;

final class HunterCrossingActivity {
    private final HunterRoute route;
    private final Map<String, String> notNow = new HashMap<>();
    private HunterNode observedNext;
    private HunterNode observedBlocked;
    private boolean multipleBlocked;
    private String observedWait;
    private HunterNode waitNode;

    HunterCrossingActivity(HunterRoute route) { this.route = route; }

    void beginSelection() { observedBlocked = null; multipleBlocked = false; }

    void finishSelection(HunterNode next) {
        observedNext = next != null ? next : multipleBlocked ? null : observedBlocked;
        if (next != null) observedWait = null;
    }

    void noteBlocked(HunterNode node) {
        if (observedBlocked == null) observedBlocked = node;
        else multipleBlocked = true;
    }

    void noteKnownPath(HunterNode node) { notNow.remove(identity(node)); }

    void noteNotNow(String reason, Iterable<HunterNode> skips) {
        observedNext = null;
        for (HunterNode node : skips) noteNotNow(node, reason, "unknown");
    }

    void noteNotNow(HunterNode node, String reason, String knownPath) {
        if (node.dimension() != route.session().dimension() || node.skip() != null || node.late() || node.kind() == HunterNode.Kind.END || !route.world().available()) return;
        if (HunterCrossingValue.CROSS.equals(node.decision()) || node.square() == HunterNode.Square.SEEN_PORTAL) { observedWait = reason; waitNode = node; }
        if (reason.equals(notNow.put(identity(node), reason))) return;
        route.runtime().log("CROSS_NOT_NOW node=" + node.id() + " reason=" + reason
            + " distanceChunks=" + route.navigation().distance(HunterCell.key(node.chunkX(), node.chunkZ())) + " knownPath=" + knownPath);
    }

    public HunterNode activityNext() {
        return observedNext != null && observedNext.dimension() == route.session().dimension() && observedNext.skip() == null && !observedNext.late()
            && (observedNext.square() == HunterNode.Square.SEEN_PORTAL || HunterCrossingValue.CROSS.equals(observedNext.decision())) ? observedNext : null;
    }

    public String activityWait() {
        if (observedWait == null || waitNode == null || waitNode.dimension() != route.session().dimension() || waitNode.skip() != null || waitNode.late()
            || !(HunterCrossingValue.CROSS.equals(waitNode.decision()) || waitNode.square() == HunterNode.Square.SEEN_PORTAL)) return null;
        return reasonText(observedWait);
    }

    public String activityReason(HunterNode node) {
        String reason = notNow.get(identity(node));
        return reason == null ? null : reasonText(reason);
    }

    private static String reasonText(String reason) {
        return switch (reason) {
            case "known-path" -> "path unknown";
            case "distance" -> "portal is too far away";
            case "postponed" -> "a player is nearby";
            case "ineligible" -> "this crossing is not eligible";
            case "open-crossing", "skip-selected", "approach-active" -> "another crossing is active";
            case "crossing-refused" -> "crossing is currently refused";
            default -> "waiting for a crossing decision";
        };
    }
}
