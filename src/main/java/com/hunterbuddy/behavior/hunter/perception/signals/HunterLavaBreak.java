package com.hunterbuddy.behavior.hunter.perception.signals;

import java.util.List;
import java.util.OptionalInt;

public final class HunterLavaBreak {
    private HunterLavaBreak() {}

    public static OptionalInt find(List<HunterLavaColumns.Counts> carriers, int minimum) {
        for (int from = minimum; from < carriers.size(); from++) for (int to = from + 1; to + minimum <= carriers.size(); to++) {
            if (to - from < minimum) continue;
            boolean zone = side(carriers.subList(from, to), true);
            boolean outside = side(carriers.subList(0, from), false) && side(carriers.subList(to, carriers.size()), false);
            boolean inverse = side(carriers.subList(from, to), false) && side(carriers.subList(0, from), true) && side(carriers.subList(to, carriers.size()), true);
            if (zone && outside || inverse) return OptionalInt.of(from);
        }
        return OptionalInt.empty();
    }

    public static boolean saturated(List<HunterLavaColumns.Counts> carriers, double factor) {
        int suspended = carriers.stream().mapToInt(HunterLavaColumns.Counts::suspended).sum();
        int arrived = carriers.stream().mapToInt(HunterLavaColumns.Counts::arrived).sum();
        return arrived > 0 && suspended * factor <= suspended + arrived;
    }

    private static boolean side(List<HunterLavaColumns.Counts> part, boolean arrivedMajority) {
        int suspended = part.stream().mapToInt(HunterLavaColumns.Counts::suspended).sum();
        int arrived = part.stream().mapToInt(HunterLavaColumns.Counts::arrived).sum();
        return arrivedMajority ? arrived > suspended : suspended > arrived;
    }
}
