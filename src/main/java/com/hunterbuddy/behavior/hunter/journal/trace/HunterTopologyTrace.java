package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

public final class HunterTopologyTrace {
    public static final class Width {
        private long unseen;
        private long unbounded;

        long unbounded() { return unbounded; }
        long unseen() { return unseen; }

        public void noteUnseen() { unseen++; }
        public void noteUnbounded() { unbounded++; }
    }

    public static final class Fit {
        private long paths;
        private long ok;
        private long hits;
        private long span;
        private long residual;
        private long noWidth;
        private long unseen;
        private long unbounded;

        String describe() {
            return "p=" + paths + ",ok=" + ok + ",h=" + hits + ",s=" + span + ",r=" + residual
                + ",w=" + noWidth + ",u=" + unseen + ",b=" + unbounded;
        }

        public void notePaths() { paths++; }
        public void noteOk() { ok++; }
        public void noteHits() { hits++; }
        public void noteSpan() { span++; }
        public void noteResidual() { residual++; }
        public void noteNoWidth() { noWidth++; }
        public void noteWidths(Width widths) { unseen += widths.unseen(); unbounded += widths.unbounded(); }
    }

    public static final class End {
        private long zeroLength;
        private long unknown;
        private long resumed;
        private long notEnoughEmpty;

        String describe() {
            return "z=" + zeroLength + ",u=" + unknown + ",r=" + resumed + ",e=" + notEnoughEmpty;
        }

        public void noteZeroLength() { zeroLength++; }
        public void noteUnknown() { unknown++; }
        public void noteResumed() { resumed++; }
        public void noteNotEnoughEmpty() { notEnoughEmpty++; }
    }

    public static final class Stop {
        private long validSamples;
        private double base;
        private double maxWidth;
        private double longestRun;
        private long rejectLong;

        String describe() {
            return "n=" + validSamples + ",b=" + base + ",w=" + maxWidth + ",run=" + longestRun + ",long=" + rejectLong;
        }

        public void noteRejectLong() { rejectLong++; }
        public void noteWidth(double width) { validSamples++; maxWidth = Math.max(maxWidth, width); }
        public void noteBaseline(double baseline) { base = baseline; }
        public void noteRun(double run) { longestRun = Math.max(longestRun, run); }
    }

    public static final class Era {
        private final Fit initial = new Fit();
        private final Fit recursive = new Fit();
        private final End end = new End();
        private final Stop stop = new Stop();

        String describe() {
            return "i[" + initial.describe() + "];r[" + recursive.describe() + "];end[" + end.describe()
                + "];stop[" + stop.describe() + "]";
        }

        public HunterTopologyTrace.End end() { return end; }
        public HunterTopologyTrace.Fit initial() { return initial; }
        public HunterTopologyTrace.Fit recursive() { return recursive; }
        public HunterTopologyTrace.Stop stop() { return stop; }
    }

    public static final class Square {
        private long core;
        private long interior;
        private long ring;
        private long isolated;
        private long crossed;

        String describe() { return "c=" + core + ",i=" + interior + ",r=" + ring + ",s=" + isolated + ",x=" + crossed; }

        public void noteCore() { core++; }
        public void noteInterior() { interior++; }
        public void noteRing() { ring++; }
        public void noteIsolated() { isolated++; }
        public void noteCrossed() { crossed++; }
    }

    private final HunterTuning tuning;
    private final int vd;
    private final Map<ChunkEra, Era> eras = new EnumMap<>(ChunkEra.class);
    private final Map<String, Square> squares = new LinkedHashMap<>();

    public HunterTopologyTrace(HunterTuning tuning, int vd) {
        this.tuning = tuning;
        this.vd = vd;
        eras.put(ChunkEra.OLD_112, new Era());
        eras.put(ChunkEra.MODERN_STORED, new Era());
    }

    public Era era(ChunkEra era) { return eras.get(era); }

    public Square square(boolean old, int side) {
        return squares.computeIfAbsent((old ? "OLD_112" : "MODERN_STORED") + "/" + side, key -> new Square());
    }

    public String describe() {
        String fits = eras.entrySet().stream().map(entry -> entry.getKey() + "{" + entry.getValue().describe() + "}")
            .collect(Collectors.joining(" "));
        String stages = squares.entrySet().stream().map(entry -> entry.getKey() + "[" + entry.getValue().describe() + "]")
            .collect(Collectors.joining(";"));
        return " tune[minHits=" + tuning.minHits() + ",minSpan=" + tuning.minSpan() + ",maxResidual=" + tuning.maxResidual()
            + ",minGap=" + tuning.minGap() + ",gapMultiplier=" + tuning.gapMultiplier() + ",vd=" + vd + "] " + fits
            + " stopCfg[f=" + tuning.stopWidthFactor() + ",len=" + tuning.stopMaxLength() + "]"
            + " squareCfg[sides=" + tuning.squareSides() + ",modern=7,known=" + tuning.minKnownPerimeter()
            + ",iso=" + tuning.isolation() + "] sq{" + stages + "}";
    }
}
