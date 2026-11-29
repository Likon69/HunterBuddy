package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAnomalies;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAnomaly;

final class HunterAnomalyView {
    private HunterAnomalyView() {}

    static JsonArray read() {
        JsonArray result = new JsonArray();
        for (HunterAnomaly anomaly : HunterAnomalies.all()) result.add(entry(anomaly));
        return result;
    }

    private static JsonObject entry(HunterAnomaly anomaly) {
        JsonObject entry = new JsonObject();
        entry.addProperty("code", anomaly.code());
        entry.addProperty("level", anomaly.level().name());
        entry.addProperty("summary", anomaly.summary());
        entry.addProperty("count", anomaly.count());
        entry.addProperty("firstAtMs", anomaly.firstAtMs());
        entry.addProperty("lastAtMs", anomaly.lastAtMs());
        entry.addProperty("notified", anomaly.notifiedAtMs() != HunterAnomaly.NEVER);
        return entry;
    }
}
