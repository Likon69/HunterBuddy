package com.hunterbuddy.behavior.hunter;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public final class HunterMeasurements {
    private final Map<ChunkEra, Totals> eras = new EnumMap<>(ChunkEra.class);
    private long captureCount;
    private long captureNanos;
    private long captureWorst;
    private long scanCount;
    private long scanNanos;
    private long scanWorst;
    private long carrotCount;
    private long carrotNanos;
    private long carrotWorst;
    private long atlasCount;
    private long atlasNanos;
    private long atlasWorst;
    private long frontsCount;
    private long frontsNanos;
    private long frontsWorst;
    private long tipSearchCount;
    private long tipSearchNanos;
    private long tipSearchWorst;

    public void capture(long nanos) {
        captureCount++;
        captureNanos += nanos;
        captureWorst = Math.max(captureWorst, nanos);
    }

    public void carrot(long nanos) {
        carrotCount++;
        carrotNanos += nanos;
        carrotWorst = Math.max(carrotWorst, nanos);
    }

    public void atlas(long nanos) {
        atlasCount++;
        atlasNanos += nanos;
        atlasWorst = Math.max(atlasWorst, nanos);
    }

    public void fronts(long nanos) {
        frontsCount++;
        frontsNanos += nanos;
        frontsWorst = Math.max(frontsWorst, nanos);
    }

    public void tipSearch(long nanos) {
        tipSearchCount++;
        tipSearchNanos += nanos;
        tipSearchWorst = Math.max(tipSearchWorst, nanos);
    }

    public void sample(ChunkEra era, Sample sample) {
        Totals totals = eras.computeIfAbsent(era, ignored -> new Totals());
        totals.chunks++;
        totals.matches += sample.matches();
        totals.compared += sample.compared();
        totals.agedFires += sample.agedFires();
        scanCount++;
        scanNanos += sample.scanNanos();
        scanWorst = Math.max(scanWorst, sample.scanNanos());
    }

    public String timing() {
        return String.format(Locale.ROOT, "CHUNK_TIMING capture_avg=%.3fms capture_worst=%.3fms scan_avg=%.3fms scan_worst=%.3fms carrot_avg=%.3fms carrot_worst=%.3fms tip_search_avg=%.3fms tip_search_worst=%.3fms fronts_avg=%.3fms fronts_worst=%.3fms atlas_avg=%.3fms atlas_worst=%.3fms",
            captureNanos / Math.max(1.0, captureCount) / 1e6, captureWorst / 1e6,
            scanNanos / Math.max(1.0, scanCount) / 1e6, scanWorst / 1e6,
            carrotNanos / Math.max(1.0, carrotCount) / 1e6, carrotWorst / 1e6,
            tipSearchNanos / Math.max(1.0, tipSearchCount) / 1e6, tipSearchWorst / 1e6,
            frontsNanos / Math.max(1.0, frontsCount) / 1e6, frontsWorst / 1e6,
            atlasNanos / Math.max(1.0, atlasCount) / 1e6, atlasWorst / 1e6);
    }

    public String era(ChunkEra era) {
        Totals totals = eras.get(era);
        if (totals == null) return era + " bedrock=unmeasured aged_fire=0";
        return String.format(Locale.ROOT, "%s bedrock=%.2f%% aged_fire=%d chunks=%d", era,
            100 * totals.matches / Math.max(1.0, totals.compared), totals.agedFires, totals.chunks);
    }

    public Map<ChunkEra, Totals> snapshot() {
        Map<ChunkEra, Totals> copy = new EnumMap<>(ChunkEra.class);
        eras.forEach((era, totals) -> {
            Totals value = new Totals();
            value.chunks = totals.chunks;
            value.matches = totals.matches;
            value.compared = totals.compared;
            value.agedFires = totals.agedFires;
            copy.put(era, value);
        });
        return copy;
    }

    public void restore(Map<ChunkEra, Totals> saved) {
        if (saved != null) eras.putAll(saved);
    }

    public record Sample(int matches, int compared, int agedFires, long scanNanos) {
    }

    public static final class Totals {
        public long chunks;
        public long matches;
        public long compared;
        public long agedFires;
    }
}
