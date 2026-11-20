package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class HunterTrailCensus {
    static final int HISTOGRAM_CAP = 64;
    private long trailChunks;
    private final Map<HunterSignal.Kind, long[]> histograms = new EnumMap<>(HunterSignal.Kind.class);

    public record Saved(long trailChunks, Map<HunterSignal.Kind, long[]> histograms) {
        public Saved {
            histograms = histograms == null ? Map.of() : Map.copyOf(histograms);
        }
    }

    public void noteTrailCell(ChunkEra era) {
        if (era.trail()) trailChunks++;
    }

    public void noteSignal(HunterSignal.Kind kind, ChunkEra era, long previous, long current) {
        if (!era.trail()) return;
        long[] histogram = histograms.computeIfAbsent(kind, ignored -> new long[HISTOGRAM_CAP + 1]);
        if (previous > 0) histogram[bucket(previous)] = Math.max(0, histogram[bucket(previous)] - 1);
        if (current > 0) histogram[bucket(current)]++;
    }

    public long carrying(HunterSignal.Kind kind) {
        long[] histogram = histograms.get(kind);
        return histogram == null ? 0 : carrying(histogram);
    }

    public double fraction(HunterSignal.Kind kind) {
        return trailChunks == 0 ? 0 : Math.min(1, (double) carrying(kind) / trailChunks);
    }

    public double median(HunterSignal.Kind kind) {
        long[] histogram = histograms.get(kind);
        return histogram == null ? 0 : median(histogram);
    }

    public double medianOutside(HunterSignal.Kind kind, List<HunterSignal> window, int minChunks) {
        long[] histogram = histograms.get(kind);
        if (histogram == null) return 0;
        long[] outside = histogram.clone();
        for (HunterSignal signal : window) {
            if (signal.kind() == kind && signal.era().trail() && signal.count() > 0) outside[bucket(signal.count())]--;
        }
        return carrying(outside) < minChunks ? 0 : median(outside);
    }

    public String describe(HunterSignal.Kind kind) {
        return String.format(Locale.ROOT, "kind=%s f=%.4f median=%.1f carrying=%d chunks=%d", kind, fraction(kind), median(kind), carrying(kind), trailChunks);
    }

    public Saved snapshot() {
        Map<HunterSignal.Kind, long[]> copy = new EnumMap<>(HunterSignal.Kind.class);
        histograms.forEach((kind, histogram) -> copy.put(kind, histogram.clone()));
        return new Saved(trailChunks, copy);
    }

    public void restore(Saved saved) {
        if (saved == null) return;
        trailChunks = saved.trailChunks();
        histograms.clear();
        saved.histograms().forEach((kind, histogram) -> {
            if (histogram != null && histogram.length == HISTOGRAM_CAP + 1) histograms.put(kind, histogram.clone());
        });
    }

    private static long carrying(long[] histogram) {
        long total = 0;
        for (int index = 1; index <= HISTOGRAM_CAP; index++) total += histogram[index];
        return total;
    }

    private static double median(long[] histogram) {
        long total = carrying(histogram);
        if (total <= 0) return 0;
        long seen = 0;
        for (int index = 1; index <= HISTOGRAM_CAP; index++) {
            seen += histogram[index];
            if (seen * 2 >= total) return index;
        }
        return HISTOGRAM_CAP;
    }

    private static int bucket(long count) { return (int) Math.min(count, HISTOGRAM_CAP); }
}
