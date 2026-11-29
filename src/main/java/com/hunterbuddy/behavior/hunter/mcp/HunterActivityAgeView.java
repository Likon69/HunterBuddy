package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.util.OptionalLong;

public final class HunterActivityAgeView {
    static final String SOURCE = "HunterJournal.activity(): time since the last HunterObserveActivity publication";

    private HunterActivityAgeView() {}

    public static JsonObject read(long tick, boolean moduleActive, boolean journalRunning, OptionalLong ageMs) {
        JsonObject result = new JsonObject();
        result.addProperty("tick", tick);
        result.addProperty("source", SOURCE);
        if (moduleActive && journalRunning && ageMs.isPresent()) {
            result.addProperty("ageMs", ageMs.getAsLong());
            return result;
        }
        result.add("ageMs", JsonNull.INSTANCE);
        result.addProperty("reason", reason(moduleActive, journalRunning));
        return result;
    }

    private static String reason(boolean moduleActive, boolean journalRunning) {
        if (!moduleActive) return "bot is off";
        if (!journalRunning) return "no run in progress";
        return "no activity published (tree suspended, world unavailable or publication failed)";
    }
}
