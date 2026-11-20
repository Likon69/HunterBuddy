package com.hunterbuddy.behavior.hunter.regear.session;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyKind;

public final class HunterRegearRounds {

    private HunterSupplyKind roundKind;
    private int rounds;
    private int rocketRounds;
    private boolean roundsDone;

    void chooseSupply(HunterSupplyKind kind) { roundKind = kind; }
    void finishChoice() { roundKind = null; }
    void complete() { roundsDone = true; }

    void advance() {
        rounds++;
        if (roundKind == HunterSupplyKind.ROCKETS) rocketRounds++;
        roundKind = null;
    }

    void clear() {
        roundKind = null;
        rounds = 0;
        rocketRounds = 0;
        roundsDone = false;
    }

    void restore(JsonObject state) {
        roundKind = state.has("roundKind") ? HunterSupplyKind.valueOf(state.get("roundKind").getAsString()) : null;
        rounds = state.has("rounds") ? state.get("rounds").getAsInt() : 0;
        rocketRounds = state.has("rocketRounds") ? state.get("rocketRounds").getAsInt() : 0;
        roundsDone = state.has("roundsDone") && state.get("roundsDone").getAsBoolean();
    }

    public HunterSupplyKind roundKind() { return roundKind; }
    public int rounds() { return rounds; }
    public int rocketRounds() { return rocketRounds; }
    boolean roundsDone() { return roundsDone; }
}
