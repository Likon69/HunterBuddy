package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterTopologyTrace;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

public final class HunterLineFit {
    public record SpanQuery(LongFunction<ChunkEra> eras, ChunkEra era, LongPredicate filled, int gap, int limit) {}

    public HunterSegment fit(List<Long> line, Map<Long, HunterCell> cells, ChunkEra era, HunterTuning tuning, long now) {
        return fit(line, cells, era, tuning, now, null);
    }

    HunterSegment fit(List<Long> line, Map<Long, HunterCell> cells, ChunkEra era, HunterTuning tuning, long now, HunterTopologyTrace.Fit trace) {
        if (trace != null) trace.notePaths();
        if (line.size() < tuning.minHits()) {
            if (trace != null) trace.noteHits();
            return null;
        }
        LineAxis axis = fitAxis(line);
        LineExtent extent = measureExtent(line, axis);
        if (extent.max() - extent.min() < tuning.minSpan() || extent.residual() > tuning.maxResidual()) {
            if (trace != null) {
                if (extent.max() - extent.min() < tuning.minSpan()) trace.noteSpan();
                else trace.noteResidual();
            }
            return null;
        }
        HunterTopologyTrace.Width cuts = trace == null ? null : new HunterTopologyTrace.Width();
        List<Double> widths = new ArrayList<>();
        for (int i = 2; i + 2 < line.size(); i += 2) {
            double width = width(line.get(i), axis.heading(), cells, era, cuts);
            if (width > 0) widths.add(width);
        }
        if (widths.isEmpty()) {
            if (trace != null) {
                trace.noteNoWidth();
                trace.noteWidths(cuts);
            }
            return null;
        }
        if (trace != null) trace.noteOk();
        List<Integer> gaps = gaps(line, cells, era);
        double gapMedian = median(gaps.stream().map(Number::doubleValue).toList());
        int angle = (int) Math.round(Math.toDegrees(axis.heading()) / 5);
        int intercept = (int) Math.round(-axis.mx() * axis.uz() + axis.mz() * axis.ux());
        int start = (int) Math.floor((axis.mx() * axis.ux() + axis.mz() * axis.uz() + extent.min()) / 32);
        int end = (int) Math.floor((axis.mx() * axis.ux() + axis.mz() * axis.uz() + extent.max()) / 32);
        String id = era + ":" + angle + ":" + intercept + ":" + start + ":" + end;
        return new HunterSegment(id, line, era, axis.heading(), median(widths), extent.residual(), gaps, gapMedian,
            gaps.stream().mapToInt(Integer::intValue).max().orElse(0), now,
            line.stream().map(cells::get).filter(cell -> cell != null && cell.era() == ChunkEra.OLD_112 && cell.has(HunterCell.VIRGIN)).count()
                / (double) Math.max(1, line.stream().map(cells::get).filter(cell -> cell != null && cell.era() == era).count()));
    }



    public int farthest(List<Long> line) {
        int farthest = 1;
        double deviation = -1;
        for (int i = 1; i < line.size() - 1; i++) {
            double offset = chordOffset(line, i);
            if (offset > deviation) {
                deviation = offset;
                farthest = i;
            }
        }
        return farthest;
    }

    private static double chordOffset(List<Long> line, int index) {
        long first = line.getFirst();
        double chordX = HunterCell.x(line.getLast()) - HunterCell.x(first);
        double chordZ = HunterCell.z(line.getLast()) - HunterCell.z(first);
        double dx = HunterCell.x(line.get(index)) - HunterCell.x(first);
        double dz = HunterCell.z(line.get(index)) - HunterCell.z(first);
        double chord = Math.hypot(chordX, chordZ);
        return chord < 1 ? Math.hypot(dx, dz) : Math.abs(dx * chordZ - dz * chordX) / chord;
    }

    public double width(long key, double heading, Map<Long, HunterCell> cells, ChunkEra era) {
        return width(key, heading, cells, era, null);
    }

    private double width(long key, double heading, Map<Long, HunterCell> cells, ChunkEra era, HunterTopologyTrace.Width trace) {
        double nx = -Math.sin(heading);
        double nz = Math.cos(heading);
        double total = 1;
        for (int direction : new int[]{-1, 1}) {
            boolean bounded = false;
            long previous = key;
            for (int step = 1; step <= 65; step++) {
                long next = HunterCell.key((int) Math.round(HunterCell.x(key) + nx * step * direction),
                    (int) Math.round(HunterCell.z(key) + nz * step * direction));
                if (next == previous) continue;
                previous = next;
                HunterCell cell = cells.get(next);
                if (cell == null || cell.era() == ChunkEra.UNSEEN) {
                    if (trace != null) trace.noteUnseen();
                    return 0;
                }
                if (cell.era() != era) {
                    bounded = true;
                    break;
                }
                total++;
            }
            if (!bounded) {
                if (trace != null) trace.noteUnbounded();
                return 0;
            }
        }
        return total;
    }

    public static double span(long key, double heading, SpanQuery query) {
        double nx = -Math.sin(heading);
        double nz = Math.cos(heading);
        double total = 1;
        for (int direction : new int[]{-1, 1}) {
            boolean bounded = false;
            int hollow = 0;
            long previous = key;
            for (int step = 1; step <= query.limit(); step++) {
                long next = HunterCell.key((int) Math.round(HunterCell.x(key) + nx * step * direction),
                    (int) Math.round(HunterCell.z(key) + nz * step * direction));
                if (next == previous) continue;
                previous = next;
                ChunkEra found = query.eras().apply(next);
                if (found == ChunkEra.UNSEEN) return 0;
                if (found == query.era() || query.filled().test(next)) {
                    total += hollow + 1;
                    hollow = 0;
                } else if (++hollow > query.gap()) {
                    bounded = true;
                    break;
                }
            }
            if (!bounded) return 0;
        }
        return total;
    }

    private List<Integer> gaps(List<Long> line, Map<Long, HunterCell> cells, ChunkEra era) {
        List<Integer> result = new ArrayList<>();
        int run = 0;
        for (long key : line) {
            HunterCell cell = cells.get(key);
            if (cell == null || cell.era() != era) run++;
            else if (run > 0) {
                result.add(run);
                run = 0;
            }
        }
        return result;
    }

    public static double median(List<Double> values) {
        if (values.isEmpty()) return 0;
        List<Double> sorted = values.stream().sorted(Comparator.naturalOrder()).toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 0 ? (sorted.get(middle - 1) + sorted.get(middle)) / 2 : sorted.get(middle);
    }

    private record LineAxis(double mx, double mz, double heading, double ux, double uz) {}
    private record LineExtent(double min, double max, double residual) {}

    private LineAxis fitAxis(List<Long> line) {
        double mx = line.stream().mapToInt(HunterCell::x).average().orElse(0);
        double mz = line.stream().mapToInt(HunterCell::z).average().orElse(0);
        double xx = 0;
        double zz = 0;
        double xz = 0;
        for (long key : line) {
            double dx = HunterCell.x(key) - mx;
            double dz = HunterCell.z(key) - mz;
            xx += dx * dx;
            zz += dz * dz;
            xz += dx * dz;
        }
        double heading = 0.5 * Math.atan2(2 * xz, xx - zz);
        double ux = Math.cos(heading);
        double uz = Math.sin(heading);
        return new LineAxis(mx, mz, heading, ux, uz);
    }

    private LineExtent measureExtent(List<Long> line, LineAxis axis) {
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        double residual = 0;
        for (long key : line) {
            double dx = HunterCell.x(key) - axis.mx();
            double dz = HunterCell.z(key) - axis.mz();
            double along = dx * axis.ux() + dz * axis.uz();
            min = Math.min(min, along);
            max = Math.max(max, along);
            residual = Math.max(residual, Math.abs(-dx * axis.uz() + dz * axis.ux()));
        }
        return new LineExtent(min, max, residual);
    }

}
