package com.hunterbuddy.behavior.hunter.crossing.choice;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public record HunterVerdict(boolean cross, double probability, Map<String, Double> byClass, HunterEconomics economics) {
    public HunterVerdict {
        byClass = Map.copyOf(byClass);
    }

    public double expected() { return economics.expected(probability); }

    public double ratio() { return economics.ratio(probability); }

    public String describe(String point) {
        Map<String, String> classes = new TreeMap<>();
        byClass.forEach((name, value) -> classes.put(name, String.format(Locale.ROOT, "%.3f", value)));
        return String.format(Locale.ROOT, "point=%s p=%.3f pk=%s C=%.1f G=%.1f move=%.1f ev=%.1f cross=%s", point, probability, classes,
            economics.cost(), economics.gain(), economics.move(), expected(), cross);
    }
}
