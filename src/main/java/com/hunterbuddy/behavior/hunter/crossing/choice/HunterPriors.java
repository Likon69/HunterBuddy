package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class HunterPriors {
    public static final String TOPOLOGY_STOP = "TOPOLOGY_STOP";
    public static final String SQUARE_LINKED = "SQUARE_LINKED";
    public static final String SQUARE_112 = "SQUARE_112";
    public static final String SQUARE_MODERN = "SQUARE_MODERN";
    public static final String SQUARE_PASSAGE = "SQUARE_PASSAGE";
    private static final Map<String, Double> DEFAULTS = defaults();

    private HunterPriors() {}

    static String slug(String crossingClass) { return crossingClass.toLowerCase(Locale.ROOT).replace('_', '-'); }

    static boolean known(String crossingClass) { return DEFAULTS.containsKey(slug(crossingClass)); }

    private static Map<String, Double> defaults() {
        Map<String, Double> priors = new LinkedHashMap<>();
        priors.put(slug(HunterSignal.Kind.MOB_GEAR.name()), 0.30);
        priors.put(slug(HunterSignal.Kind.PERSISTENT_MOB.name()), 0.30);
        priors.put(slug(HunterSignal.Kind.ENDERMAN_BLOCK.name()), 0.30);
        priors.put(slug(HunterSignal.Kind.ENDERMAN_CARRY.name()), 0.05);
        priors.put(slug(HunterSignal.Kind.MOB_OUT_OF_PLACE.name()), 0.30);
        priors.put(slug(HunterSignal.Kind.XP.name()), 0.10);
        priors.put(slug(HunterSignal.Kind.MOB_MASS.name()), 0.08);
        priors.put(slug(HunterSignal.Kind.LAVA_FLOW.name()), 0.05);
        priors.put(slug(HunterSignal.Kind.MOB_EQUIPPED.name()), 0.05);
        priors.put(slug(TOPOLOGY_STOP), 0.35);
        return Collections.unmodifiableMap(priors);
    }

    public static Map<String, Double> defaultValues() { return DEFAULTS; }
}
