package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTrailCensus;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterMotifRules {
    private static final Set<HunterSignal.Kind> STRONG = EnumSet.of(HunterSignal.Kind.MOB_GEAR, HunterSignal.Kind.PERSISTENT_MOB,
        HunterSignal.Kind.ENDERMAN_BLOCK, HunterSignal.Kind.MOB_OUT_OF_PLACE);
    private static final Set<HunterSignal.Kind> CONCENTRATED = EnumSet.of(HunterSignal.Kind.LAVA_FLOW, HunterSignal.Kind.MOB_MASS,
        HunterSignal.Kind.ENDERMAN_CARRY);
    private static final Set<HunterSignal.Kind> PLAIN = EnumSet.of(HunterSignal.Kind.XP, HunterSignal.Kind.MOB_EQUIPPED);
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final double CHUNK_CENTER = 8;
    private final HunterSettings settings;

    public HunterMotifRules(HunterSettings settings) { this.settings = settings; }

    public List<HunterSignal> window(HunterGrid grid, int chunkX, int chunkZ, long now) {
        int radius = settings.integer("motif-window-chunks");
        double reach = (radius + 1.5) * BLOCKS_PER_CHUNK * Math.sqrt(2);
        List<HunterSignal> window = new ArrayList<>();
        for (HunterSignal signal : grid.signals(chunkX * BLOCKS_PER_CHUNK + CHUNK_CENTER, chunkZ * BLOCKS_PER_CHUNK + CHUNK_CENTER, (int) Math.ceil(reach),
            now, settings.signalPolicy())) {
            if (relevant(signal.kind()) && Math.max(Math.abs(signal.chunkX() - chunkX), Math.abs(signal.chunkZ() - chunkZ)) <= radius) window.add(signal);
        }
        return window;
    }

    public int windowChunks() { return settings.integer("motif-window-chunks"); }

    public boolean relevant(HunterSignal.Kind kind) { return STRONG.contains(kind) || CONCENTRATED.contains(kind) || PLAIN.contains(kind); }

    public Map<HunterSignal.Kind, Long> counts(List<HunterSignal> window) {
        Map<HunterSignal.Kind, Long> counts = new EnumMap<>(HunterSignal.Kind.class);
        for (HunterSignal signal : window) counts.merge(signal.kind(), signal.count(), Long::sum);
        return counts;
    }

    public boolean strongAlone(Map<HunterSignal.Kind, Long> counts) {
        return STRONG.stream().anyMatch(kind -> counts.getOrDefault(kind, 0L) >= 1);
    }

    public boolean cumulated(List<HunterSignal> window, HunterTrailCensus census) {
        Set<HunterSignal.Kind> present = cumulating(window, census);
        int weights = present.stream().mapToInt(kind -> settings.signalPolicy().weight(kind)).sum();
        return present.size() >= 2 && weights >= settings.integer("motif-cumul-threshold");
    }

    public Set<HunterSignal.Kind> valueKinds(List<HunterSignal> window, HunterTrailCensus census) {
        Set<HunterSignal.Kind> kinds = cumulating(window, census);
        window.stream().map(HunterSignal::kind).filter(STRONG::contains).forEach(kinds::add);
        return kinds;
    }

    public boolean concentrated(HunterSignal.Kind kind, List<HunterSignal> window, HunterTrailCensus census) {
        List<Long> chunks = window.stream().filter(signal -> signal.kind() == kind).map(HunterSignal::count)
            .sorted(Comparator.reverseOrder()).limit(settings.integer("motif-max-chunks")).toList();
        double median = census.medianOutside(kind, window, settings.integer("census-min-chunks"));
        long total = 0;
        for (int index = 0; index < chunks.size(); index++) {
            total += chunks.get(index);
            if (total >= required(kind, median, index + 1)) return true;
        }
        return false;
    }

    private Set<HunterSignal.Kind> cumulating(List<HunterSignal> window, HunterTrailCensus census) {
        Set<HunterSignal.Kind> present = EnumSet.noneOf(HunterSignal.Kind.class);
        for (HunterSignal signal : window) {
            if (PLAIN.contains(signal.kind())) present.add(signal.kind());
            else if (CONCENTRATED.contains(signal.kind()) && concentrated(signal.kind(), window, census)) present.add(signal.kind());
        }
        return present;
    }

    private double required(HunterSignal.Kind kind, double median, int chunks) {
        return Math.max(settings.integer(floorSetting(kind)), settings.decimal("motif-concentration-factor") * median * chunks);
    }

    private static String floorSetting(HunterSignal.Kind kind) {
        return switch (kind) {
            case MOB_MASS -> "motif-mob-mass-min-total";
            case ENDERMAN_CARRY -> "motif-enderman-carry-min-total";
            default -> "motif-lava-flow-min-total";
        };
    }
}
