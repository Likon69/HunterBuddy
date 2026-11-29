package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingAim;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.mcp.game.McpCoords;
import net.minecraft.util.math.BlockPos;

public final class McpCrossingView {
    private static final String OBSERVED = "observed";
    private static final String DECISION = "decision";
    private static final String UNAVAILABLE = "unavailable";

    private McpCrossingView() {}

    public static JsonObject read(HunterCheckContext check, Boolean ordered, McpCoords coords, String dimension) {
        JsonObject result = new JsonObject();
        if (check == null) {
            result.addProperty("active", false);
            result.addProperty("provenance", OBSERVED);
            return result;
        }
        result.addProperty("active", true);
        result.add("checkId", field(check.id(), OBSERVED, "HunterCheckContext.id"));
        result.add("ordered", ordered == null ? unavailable("no skip node") : field(ordered, DECISION, "HunterPilot.crossingOrdered(skipNode)"));
        result.add("stage", field(check.stages().current(), OBSERVED, "HunterCheckStages.current"));
        HunterCrossingAim aim = check.aim();
        result.add("attempt", field(aim.attemptNumber(), OBSERVED, "HunterCrossingAim.attemptNumber"));
        result.add("attemptsLeft", field(aim.attemptsLeft(), OBSERVED, "HunterCrossingAim.attemptsLeft"));
        result.add("target", position(aim.target(), coords, dimension));
        result.add("targetsTried", tried(aim, coords, dimension));
        result.add("frameComplete", field(check.frameComplete(), OBSERVED, "HunterCheckContext.frameComplete"));
        result.add("sourcePortalPresent", field(check.sourcePortalLit(), OBSERVED, "HunterCheckContext.sourcePortalLit (sourcePortal() != null)"));
        return result;
    }

    private static JsonArray tried(HunterCrossingAim aim, McpCoords coords, String dimension) {
        JsonArray list = new JsonArray();
        for (BlockPos point : aim.tried()) list.add(position(point, coords, dimension));
        return list;
    }

    private static JsonElement position(BlockPos point, McpCoords coords, String dimension) {
        if (point == null) return unavailable("no target");
        JsonObject result = new JsonObject();
        try {
            result.add("value", coords.position(dimension, point.getX(), point.getY(), point.getZ()));
        } catch (IllegalArgumentException error) { return unavailable("position unreadable"); }
        result.addProperty("provenance", OBSERVED);
        result.addProperty("source", "HunterCrossingAim");
        return result;
    }

    private static JsonObject field(Object value, String provenance, String source) {
        JsonObject result = new JsonObject();
        if (value instanceof Boolean flag) result.addProperty("value", flag);
        else if (value instanceof Number number) result.addProperty("value", number);
        else result.addProperty("value", String.valueOf(value));
        result.addProperty("provenance", provenance);
        result.addProperty("source", source);
        return result;
    }

    public static JsonObject unavailable(String reason) {
        JsonObject result = new JsonObject();
        result.addProperty("provenance", UNAVAILABLE);
        result.addProperty("reason", reason);
        return result;
    }
}
