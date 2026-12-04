package com.hunterbuddy.behavior.hunter.regear.session;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import net.minecraft.util.math.BlockPos;

final class HunterRegearSnapshot {
    private HunterRegearSnapshot() {}

    record State(String dimension, boolean started, boolean done, boolean requested, String requestReason, boolean suppliesTaken, boolean stored,
                 HunterRegearRounds rounds, boolean elytrasExhausted, String shortage, boolean shulkerChosen,
                 BlockPos shulkerPos, HunterRegearChest service, HunterRegearChest spare, HunterRegearBox box) {}

    static final class Saved {
        private final JsonObject state;

        private Saved(JsonObject state) { this.state = state; }

        String dimension() { return state.get("dimension").getAsString(); }
        boolean started() { return state.get("started").getAsBoolean(); }
        boolean done() { return state.get("done").getAsBoolean(); }
        boolean requested() { return state.get("requested").getAsBoolean(); }
        boolean suppliesTaken() { return state.get("suppliesTaken").getAsBoolean(); }
        boolean stored() { return state.get("stored").getAsBoolean(); }
        JsonObject rounds() { return state; }
        String requestReason() { return state.has("requestReason") ? state.get("requestReason").getAsString() : null; }
        boolean elytrasExhausted() { return state.has("elytrasBelowMinimum") && state.get("elytrasBelowMinimum").getAsBoolean(); }
        String shortage() { return state.has("shortage") ? state.get("shortage").getAsString() : null; }
        BlockPos shulkerPos() { return state.has("shulkerPos") ? HunterRegearChest.position(state.getAsJsonObject("shulkerPos")) : null; }
        JsonObject service() { return state.getAsJsonObject("service"); }
        JsonObject spare() { return state.getAsJsonObject("spare"); }
        JsonObject box() { return state.has("box") ? state.getAsJsonObject("box") : null; }
        boolean shulkerChosen() { return state.get("shulkerChosen").getAsBoolean(); }
    }

    static Saved read(String text) { return new Saved(JsonParser.parseString(text).getAsJsonObject()); }

    static JsonObject write(State saved) {
        JsonObject state = new JsonObject();
        state.addProperty("dimension", saved.dimension());
        state.addProperty("started", saved.started());
        state.addProperty("done", saved.done());
        state.addProperty("requested", saved.requested());
        if (saved.requestReason() != null) state.addProperty("requestReason", saved.requestReason());
        state.addProperty("suppliesTaken", saved.suppliesTaken());
        state.addProperty("stored", saved.stored());
        if (saved.rounds().roundKind() != null) state.addProperty("roundKind", saved.rounds().roundKind().name());
        state.addProperty("rounds", saved.rounds().rounds());
        state.addProperty("rocketRounds", saved.rounds().rocketRounds());
        state.addProperty("roundsDone", saved.rounds().roundsDone());
        state.addProperty("elytrasBelowMinimum", saved.elytrasExhausted());
        if (saved.shortage() != null) state.addProperty("shortage", saved.shortage());
        state.addProperty("shulkerChosen", saved.shulkerChosen());
        if (saved.shulkerPos() != null) state.add("shulkerPos", HunterRegearChest.position(saved.shulkerPos()));
        state.add("service", saved.service().json());
        state.add("spare", saved.spare().json());
        state.add("box", saved.box().json());
        return state;
    }
}
