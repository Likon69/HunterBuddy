package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterLavaColumns;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTrailCensus;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class HunterMotifRules {
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final double CHUNK_CENTER = 8;

    private final HunterSettings settings;
    private final HunterMotifVotes votes;
    private final HunterParallelSignals parallel;
    private final HunterLavaTrails lava;

    public HunterMotifRules(HunterSettings settings, Consumer<String> log, Supplier<List<HunterSearchTarget>> targets, Supplier<HunterLavaColumns> columns) {
        this.settings = settings;
        votes = new HunterMotifVotes(settings, log);
        parallel = new HunterParallelSignals(settings, targets);
        lava = new HunterLavaTrails(settings, columns, log);
    }

    public List<HunterSignal> window(HunterGrid grid, HunterDimension dimension, int chunkX, int chunkZ, long now) {
        int radius = settings.integer("motif-window-chunks");
        double reach = (radius + 1.5) * BLOCKS_PER_CHUNK * Math.sqrt(2);
        List<HunterSignal> window = new ArrayList<>();
        for (HunterSignal signal : grid.signals(chunkX * BLOCKS_PER_CHUNK + CHUNK_CENTER, chunkZ * BLOCKS_PER_CHUNK + CHUNK_CENTER, (int) Math.ceil(reach),
            now, settings.signalPolicy())) {
            if (votes.votes(signal.kind(), dimension) && Math.max(Math.abs(signal.chunkX() - chunkX), Math.abs(signal.chunkZ() - chunkZ)) <= radius) {
                window.add(signal);
                votes.note(signal, dimension);
            }
        }
        parallelSignals(dimension, chunkX, chunkZ, now).forEach(signal -> {
            window.add(signal);
            votes.note(signal, dimension);
        });
        if (settings.lavaFlowCounted()) lava.addTo(window, grid, chunkX, chunkZ, now);
        return window;
    }

    public List<HunterSignal> parallelSignals(HunterDimension dimension, int chunkX, int chunkZ, long now) { return parallel.of(dimension, chunkX, chunkZ, now); }

    public int windowChunks() { return settings.integer("motif-window-chunks"); }

    public boolean relevant(HunterSignal.Kind kind) { return votes.relevant(kind); }

    public boolean votes(HunterSignal.Kind kind, HunterDimension dimension) { return votes.votes(kind, dimension); }

    public Map<HunterSignal.Kind, Long> counts(List<HunterSignal> window) {
        Map<HunterSignal.Kind, Long> counts = new EnumMap<>(HunterSignal.Kind.class);
        for (HunterSignal signal : window) counts.merge(signal.kind(), signal.count(), Long::sum);
        return counts;
    }

    public boolean strongAlone(Map<HunterSignal.Kind, Long> counts) {
        return counts.keySet().stream().anyMatch(kind -> HunterMotifVotes.strong(kind) && counts.getOrDefault(kind, 0L) >= 1);
    }

    public boolean cumulated(List<HunterSignal> window, HunterTrailCensus census) {
        Set<HunterSignal.Kind> present = cumulating(window, census);
        int weights = familyWeight(present, kind -> settings.signalPolicy().weight(kind));
        return distinctTypes(present) >= 2 && weights >= settings.integer("motif-cumul-threshold");
    }

    private static boolean lavaFamily(Set<HunterSignal.Kind> present) {
        return present.contains(HunterSignal.Kind.LAVA_FLOW) && present.contains(HunterSignal.Kind.LAVA_STOP);
    }

    static int distinctTypes(Set<HunterSignal.Kind> present) { return present.size() - (lavaFamily(present) ? 1 : 0); }

    static int familyWeight(Set<HunterSignal.Kind> present, java.util.function.ToIntFunction<HunterSignal.Kind> weight) {
        int total = present.stream().mapToInt(weight).sum();
        return lavaFamily(present) ? total - Math.min(weight.applyAsInt(HunterSignal.Kind.LAVA_FLOW), weight.applyAsInt(HunterSignal.Kind.LAVA_STOP)) : total;
    }

    public Set<HunterSignal.Kind> valueKinds(List<HunterSignal> window, HunterTrailCensus census) {
        Set<HunterSignal.Kind> kinds = cumulating(window, census);
        window.stream().map(HunterSignal::kind).filter(HunterMotifVotes::strong).forEach(kinds::add);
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
            if (HunterMotifVotes.plain(signal.kind())) present.add(signal.kind());
            else if (HunterMotifVotes.concentrated(signal.kind()) && concentrated(signal.kind(), window, census)) present.add(signal.kind());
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
