package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public final class HunterMeasurements {
    private static final long SLOW_TICK_NANOS = 25_000_000L;
    private static final long SLOW_TICK_SPACING_MS = 1_000L;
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
    private final Stat pilot = new Stat();
    private final Stat extend = new Stat();
    private final Stat candidates = new Stat();
    private final Stat chosen = new Stat();
    private final Stat walks = new Stat();
    private final Stat panel = new Stat();
    private final Stat search = new Stat();
    private final Stat decide = new Stat();
    private final Stat refresh = new Stat();
    private final Stat refusals = new Stat();
    private final Stat pick = new Stat();
    private final Stat lineTrails = new Stat();
    private final Stat keepBits = new Stat();
    private final Stat searches = new Stat();
    private final Stat regions = new Stat();
    private long tickPilot;
    private long tickExtend;
    private long tickCandidates;
    private long tickChosen;
    private long tickRegions;
    private long tickScan;
    private long tickSearch;
    private long tickDecide;
    private long tickRefresh;
    private long tickRefusals;
    private long tickSearches;
    private long lastSlowTickMs;

    public void pilot(long nanos) {
        pilot.add(nanos);
        tickPilot = nanos;
    }

    public void extend(long nanos) {
        extend.add(nanos);
        tickExtend = nanos;
    }

    public void candidates(long nanos) {
        candidates.add(nanos);
        tickCandidates = nanos;
    }

    public void chosen(long nanos) {
        chosen.add(nanos);
        tickChosen = nanos;
    }

    public void walks(long count) { walks.add(count); }

    public void panel(long nanos) { panel.add(nanos); }

    public void search(long nanos) {
        search.add(nanos);
        tickSearch += nanos;
    }

    public void decide(long nanos) {
        decide.add(nanos);
        tickDecide += nanos;
    }

    public void refresh(long nanos) {
        refresh.add(nanos);
        tickRefresh += nanos;
    }

    public void refusals(long nanos) {
        refusals.add(nanos);
        tickRefusals += nanos;
    }

    public void pick(long nanos) { pick.add(nanos); }

    public void keepBits(long nanos) { keepBits.add(nanos); }

    public void lineTrails(long nanos) { lineTrails.add(nanos); }

    public void searches(long count) {
        searches.add(count);
        tickSearches = count;
    }

    public void regions(long nanos) {
        regions.add(nanos);
        tickRegions += nanos;
    }

    public String flushTick(long nowMs) { return slowTick(0, nowMs); }

    public String slowTick(long carrotNanos, long nowMs) {
        long total = carrotNanos + tickRegions + tickScan;
        String line = total < SLOW_TICK_NANOS || nowMs - lastSlowTickMs < SLOW_TICK_SPACING_MS ? null : String.format(Locale.ROOT,
            "SLOW_TICK total=%.1fms pilot=%.1fms extend=%.1fms candidates=%.1fms chosen=%.1fms regions=%.1fms scan=%.1fms search=%.1fms decide=%.1fms refresh=%.1fms refusals=%.1fms searches=%d",
            total / 1e6, tickPilot / 1e6, tickExtend / 1e6, tickCandidates / 1e6, tickChosen / 1e6, tickRegions / 1e6, tickScan / 1e6,
            tickSearch / 1e6, tickDecide / 1e6, tickRefresh / 1e6, tickRefusals / 1e6, tickSearches);
        if (line != null) lastSlowTickMs = nowMs;
        tickPilot = 0;
        tickExtend = 0;
        tickCandidates = 0;
        tickChosen = 0;
        tickRegions = 0;
        tickScan = 0;
        tickSearch = 0;
        tickDecide = 0;
        tickRefresh = 0;
        tickRefusals = 0;
        tickSearches = 0;
        return line;
    }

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
        totals.noteSample(sample);
        scanCount++;
        scanNanos += sample.scanNanos();
        tickScan += sample.scanNanos();
        scanWorst = Math.max(scanWorst, sample.scanNanos());
    }

    public String timing() {
        return String.format(Locale.ROOT,
            "CHUNK_TIMING capture_avg=%.3fms capture_worst=%.3fms scan_avg=%.3fms scan_worst=%.3fms carrot_avg=%.3fms carrot_worst=%.3fms tip_search_avg=%.3fms tip_search_worst=%.3fms fronts_avg=%.3fms fronts_worst=%.3fms atlas_avg=%.3fms atlas_worst=%.3fms pilot_avg=%.3fms pilot_worst=%.3fms extend_avg=%.3fms extend_worst=%.3fms candidates_avg=%.3fms candidates_worst=%.3fms chosen_avg=%.3fms chosen_worst=%.3fms walks_avg=%.2f walks_worst=%d panel_avg=%.3fms panel_worst=%.3fms regions_avg=%.3fms regions_worst=%.3fms search_avg=%.3fms search_worst=%.3fms decide_avg=%.3fms decide_worst=%.3fms refresh_avg=%.3fms refresh_worst=%.3fms refusals_avg=%.3fms refusals_worst=%.3fms searches_avg=%.2f searches_worst=%d pick_avg=%.3fms pick_worst=%.3fms",
            captureNanos / Math.max(1.0, captureCount) / 1e6, captureWorst / 1e6,
            scanNanos / Math.max(1.0, scanCount) / 1e6, scanWorst / 1e6,
            carrotNanos / Math.max(1.0, carrotCount) / 1e6, carrotWorst / 1e6,
            tipSearchNanos / Math.max(1.0, tipSearchCount) / 1e6, tipSearchWorst / 1e6,
            frontsNanos / Math.max(1.0, frontsCount) / 1e6, frontsWorst / 1e6,
            atlasNanos / Math.max(1.0, atlasCount) / 1e6, atlasWorst / 1e6,
            pilot.average() / 1e6, pilot.worst / 1e6, extend.average() / 1e6, extend.worst / 1e6,
            candidates.average() / 1e6, candidates.worst / 1e6, chosen.average() / 1e6, chosen.worst / 1e6,
            walks.average(), walks.worst, panel.average() / 1e6, panel.worst / 1e6, regions.average() / 1e6, regions.worst / 1e6,
            search.average() / 1e6, search.worst / 1e6, decide.average() / 1e6, decide.worst / 1e6, refresh.average() / 1e6, refresh.worst / 1e6,
            refusals.average() / 1e6, refusals.worst / 1e6, searches.average(), searches.worst, pick.average() / 1e6, pick.worst / 1e6)
            + String.format(Locale.ROOT, " line_trails_avg=%.3fms line_trails_worst=%.3fms keep_bits_avg=%.3fms keep_bits_worst=%.3fms",
                lineTrails.average() / 1e6, lineTrails.worst / 1e6, keepBits.average() / 1e6, keepBits.worst / 1e6);
    }

    public String era(ChunkEra era) {
        Totals totals = eras.get(era);
        if (totals == null) return era + " bedrock=unmeasured aged_fire=0";
        return String.format(Locale.ROOT, "%s bedrock=%.2f%% aged_fire=%d chunks=%d", era,
            100 * totals.matches() / Math.max(1.0, totals.compared()), totals.agedFires(), totals.chunks());
    }

    public Map<ChunkEra, Totals> snapshot() {
        Map<ChunkEra, Totals> copy = new EnumMap<>(ChunkEra.class);
        eras.forEach((era, totals) -> {
            Totals value = new Totals();
            value.copyFrom(totals);
            copy.put(era, value);
        });
        return copy;
    }

    public void restore(Map<ChunkEra, Totals> saved) {
        if (saved != null) eras.putAll(saved);
    }

    private static final class Stat {
        private long count;
        private long total;
        private long worst;

        void add(long value) {
            count++;
            total += value;
            worst = Math.max(worst, value);
        }

        double average() { return total / Math.max(1.0, count); }
    }

    public record Sample(int matches, int compared, int agedFires, long scanNanos) {
    }

    public static final class Totals {
        private long chunks;
        private long matches;
        private long compared;
        private long agedFires;

        long agedFires() { return agedFires; }
        public long chunks() { return chunks; }
        long compared() { return compared; }
        long matches() { return matches; }

        void noteSample(Sample sample) {
            chunks++;
            matches += sample.matches();
            compared += sample.compared();
            agedFires += sample.agedFires();
        }

        void copyFrom(Totals source) {
            chunks = source.chunks;
            matches = source.matches;
            compared = source.compared;
            agedFires = source.agedFires;
        }
    }
}
