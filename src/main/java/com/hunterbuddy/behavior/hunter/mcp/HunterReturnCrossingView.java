package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.game.McpDimension;

public final class HunterReturnCrossingView {
    static final String ORDERED_LIMIT = "ordered is true only while a map order for a crossing is registered and the selected crossing node has the same id as that order's node. "
        + "It does not say the crossing was accepted, started by the order or succeeded, it is false for a return crossing and for a node the player marked, "
        + "and it is cleared when the order ends.";

    private HunterReturnCrossingView() {}

    public static JsonObject read(HunterCheckContext check, HunterCrossing open, McpCoords coords) {
        JsonObject result = new JsonObject();
        result.addProperty("source", "HunterCheckContext.returning()/inPlace(), HunterPassageZones.openCrossing()");
        result.addProperty("checkIsReturn", check != null && check.returning());
        result.addProperty("checkIsInPlace", check != null && check.inPlace());
        result.add("open", open == null ? none() : open(open, coords));
        return result;
    }

    private static JsonObject none() {
        JsonObject result = new JsonObject();
        result.addProperty("present", false);
        return result;
    }

    private static JsonObject open(HunterCrossing crossing, McpCoords coords) {
        String from = McpDimension.key(crossing.from().key());
        JsonObject result = new JsonObject();
        result.addProperty("present", true);
        result.addProperty("id", coords.text(crossing.id(), from));
        result.addProperty("from", crossing.from().name());
        result.addProperty("to", crossing.to().name());
        result.addProperty("origin", crossing.origin().name());
        result.addProperty("returnAttempts", crossing.returnAttempts());
        result.addProperty("returnsExhausted", crossing.returnsExhausted());
        result.addProperty("synthetic", crossing.synthetic());
        result.add("source", point(crossing.source(), from, coords));
        return result;
    }

    private static JsonObject point(HunterCheckPoint point, String dimension, McpCoords coords) {
        JsonObject result = new JsonObject();
        if (point == null) {
            result.addProperty("reason", "no source");
            return result;
        }
        try {
            result.add("value", coords.position(dimension, point.x(), point.y(), point.z()));
        } catch (IllegalArgumentException error) { result.addProperty("reason", "position unreadable"); }
        return result;
    }
}
