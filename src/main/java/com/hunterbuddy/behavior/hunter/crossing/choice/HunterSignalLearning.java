package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HunterSignalLearning {
    private final HunterSettings settings;
    private final Map<String, double[]> counts = new HashMap<>();

    public HunterSignalLearning(HunterSettings settings) { this.settings = settings; }

    public double upper(String crossingClass, double deviations) {
        double[] beta = beta(crossingClass);
        double total = beta[0] + beta[1];
        double deviation = Math.sqrt(beta[0] * beta[1] / (total * total * (total + 1)));
        return Math.min(1, beta[0] / total + deviations * deviation);
    }

    public void succeeded(List<String> classes) { classes.forEach(crossingClass -> beta(crossingClass)[0]++); }

    public void failed(List<String> classes) { classes.forEach(crossingClass -> beta(crossingClass)[1]++); }

    public Map<String, HunterBetaCount> snapshot() {
        Map<String, HunterBetaCount> copy = new HashMap<>();
        counts.forEach((crossingClass, beta) -> copy.put(crossingClass, new HunterBetaCount(beta[0], beta[1])));
        return copy;
    }

    public void restore(Map<String, HunterBetaCount> saved) {
        counts.clear();
        saved.forEach((crossingClass, beta) -> counts.put(crossingClass, new double[] {beta.alpha(), beta.beta()}));
    }

    private double[] beta(String crossingClass) {
        return counts.computeIfAbsent(crossingClass, ignored -> {
            double strength = settings.decimal("prior-strength");
            double prior = prior(crossingClass);
            return new double[] {prior * strength, (1 - prior) * strength};
        });
    }

    private double prior(String crossingClass) {
        return switch (crossingClass) {
            case HunterPriors.SQUARE_LINKED -> settings.decimal("high-probability");
            case HunterPriors.SQUARE_112, HunterPriors.SQUARE_MODERN, HunterPriors.SQUARE_PASSAGE -> settings.decimal("unlinked-square-probability");
            default -> HunterPriors.known(crossingClass) ? settings.decimal("prior-" + HunterPriors.slug(crossingClass)) : settings.decimal("unlinked-square-probability");
        };
    }
}
