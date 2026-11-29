package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.journal.run.HunterPreflight;
import com.hunterbuddy.behavior.hunter.journal.run.HunterPreflightLast;

final class HunterPreflightView {
    private HunterPreflightView() {}

    static JsonObject read() {
        HunterPreflight preflight = HunterPreflightLast.latest();
        JsonObject result = new JsonObject();
        result.addProperty("available", preflight != null);
        if (preflight == null) return result;
        JsonObject supplies = new JsonObject();
        for (HunterPreflight.Supply supply : preflight.supplies()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("have", supply.have());
            if (supply.minimum() != HunterPreflight.NO_MINIMUM) entry.addProperty("minimum", supply.minimum());
            supplies.add(supply.name(), entry);
        }
        result.add("supplies", supplies);
        result.addProperty("elytraDurability", preflight.elytraDurability());
        result.addProperty("pickaxes", preflight.pickaxes());
        JsonObject support = new JsonObject();
        preflight.support().forEach(support::addProperty);
        result.add("support", support);
        result.addProperty("line", preflight.line());
        return result;
    }
}
