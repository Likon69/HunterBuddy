package com.hunterbuddy.behavior.hunter.crossing.choice;

public record HunterVerdict(boolean cross, double probability, HunterEconomics economics) {
    public double expected() { return economics.expected(probability); }

    public double ratio() { return economics.ratio(probability); }
}
