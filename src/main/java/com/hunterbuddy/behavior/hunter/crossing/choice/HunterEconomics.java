package com.hunterbuddy.behavior.hunter.crossing.choice;

public record HunterEconomics(double cost, double gain, double move) {
    public double expected(double probability) { return probability * gain - cost - move; }

    public double ratio(double probability) { return cost <= 0 ? 0 : expected(probability) / cost; }
}
