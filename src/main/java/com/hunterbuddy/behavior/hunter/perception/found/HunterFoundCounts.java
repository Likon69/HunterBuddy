package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import java.util.Map;

public record HunterFoundCounts(long storage, long shulkers, long life, long support) {
    public static HunterFoundCounts of(Map<HunterSignal.Kind, Long> counts) {
        long storage = sum(counts, HunterSignal.Kind.SHULKER, HunterSignal.Kind.CHEST, HunterSignal.Kind.CONTAINER_OPEN);
        long life = sum(counts, HunterSignal.Kind.BED, HunterSignal.Kind.TAMED, HunterSignal.Kind.FRAME, HunterSignal.Kind.ARMOR_STAND, HunterSignal.Kind.SIGN);
        long support = storage + sum(counts, HunterSignal.Kind.PLAYER_BLOCK, HunterSignal.Kind.ROOF_BLOCK, HunterSignal.Kind.ROOF_HOLE);
        return new HunterFoundCounts(storage, sum(counts, HunterSignal.Kind.SHULKER), life, support);
    }

    private static long sum(Map<HunterSignal.Kind, Long> counts, HunterSignal.Kind... kinds) {
        long total = 0;
        for (HunterSignal.Kind kind : kinds) total += counts.getOrDefault(kind, 0L);
        return total;
    }
}
