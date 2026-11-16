package com.hunterbuddy.behavior.hunter;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

final class HunterTopologyTrace {
    static final class Width {
        long unseen;
        long unbounded;
    }

    static final class Fit {
        long paths;
        long ok;
        long hits;
        long span;
        long residual;
        long noWidth;
        long unseen;
        long unbounded;

        String describe() {
            return "p=" + paths + ",ok=" + ok + ",h=" + hits + ",s=" + span + ",r=" + residual
                + ",w=" + noWidth + ",u=" + unseen + ",b=" + unbounded;
        }
    }

    static final class End {
        long zeroLength;
        long unknown;
        long resumed;
        long notEnoughEmpty;

        String describe() {
            return "z=" + zeroLength + ",u=" + unknown + ",r=" + resumed + ",e=" + notEnoughEmpty;
        }
    }

    static final class Stop {
        long validSamples;
        double base;
        double maxWidth;
        double longestRun;
        long rejectLong;

        String describe() {
            return "n=" + validSamples + ",b=" + base + ",w=" + maxWidth + ",run=" + longestRun + ",long=" + rejectLong;
        }
    }

    static final class Era {
        final Fit initial = new Fit();
        final Fit recursive = new Fit();
        final End end = new End();
        final Stop stop = new Stop();

        String describe() {
            return "i[" + initial.describe() + "];r[" + recursive.describe() + "];end[" + end.describe()
                + "];stop[" + stop.describe() + "]";
        }
    }

    static final class Square {
        long core;
        long interior;
        long ring;
        long isolated;

        String describe() { return "c=" + core + ",i=" + interior + ",r=" + ring + ",s=" + isolated; }
    }

    private final HunterTuning tuning;
    private final int vd;
    private final Map<ChunkEra, Era> eras = new EnumMap<>(ChunkEra.class);
    private final Map<String, Square> squares = new LinkedHashMap<>();

    HunterTopologyTrace(HunterTuning tuning, int vd) {
        this.tuning = tuning;
        this.vd = vd;
        eras.put(ChunkEra.OLD_112, new Era());
        eras.put(ChunkEra.MODERN_STORED, new Era());
    }

    Era era(ChunkEra era) { return eras.get(era); }

    Square square(boolean old, int side) {
        return squares.computeIfAbsent((old ? "OLD_112" : "MODERN_STORED") + "/" + side, key -> new Square());
    }

    String describe() {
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
