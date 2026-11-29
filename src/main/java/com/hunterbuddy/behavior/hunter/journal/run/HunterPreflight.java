package com.hunterbuddy.behavior.hunter.journal.run;

import java.util.List;
import java.util.Map;

public record HunterPreflight(List<Supply> supplies, long elytraDurability, int pickaxes, Map<String, Boolean> support) {
    public static final int NO_MINIMUM = -1;

    public record Supply(String name, int have, int minimum) {
        String text() { return have + "/" + (minimum == NO_MINIMUM ? "n/a" : String.valueOf(minimum)); }
    }

    public String line() {
        StringBuilder line = new StringBuilder("PREFLIGHT");
        for (Supply supply : supplies) line.append(' ').append(supply.name()).append('=').append(supply.text());
        line.append(" elytraDurability=").append(elytraDurability).append(" pickaxes=").append(pickaxes);
        support.forEach((name, active) -> line.append(" support.").append(name).append('=').append(active ? "on" : "off"));
        return line.toString();
    }
}
