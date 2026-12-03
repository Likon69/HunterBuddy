package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class HunterBitPlan {
    record Result(HunterSelectionPlan plan, Map<String, HunterTrailMap.Branch> branches) {}

    private record Placed(HunterLineBit bit, int at) {}

    private static final double BLOCKS_PER_CHUNK = 16;

    private HunterBitPlan() {}

    static int radius(int measured, int client, int fixed) {
        int radius = fixed;
        if (measured > 0) radius = Math.min(radius, measured);
        if (client > 0) radius = Math.min(radius, client);
        return radius;
    }

    static Result expand(HunterSelectionPlan plan, Map<String, HunterTrailMap.Branch> branches, Map<String, List<HunterLineBit>> bits,
                         double factor, int radius, Consumer<String> log) {
        Map<String, HunterTrailMap.Branch> merged = new HashMap<>(branches);
        List<HunterSelectionPlan.Step> steps = new ArrayList<>();
        int flown = 0, covered = 0;
        for (HunterSelectionPlan.Step step : plan.steps()) {
            HunterTrailMap.Branch branch = branches.get(step.id());
            List<HunterLineBit> own = bits.getOrDefault(step.id(), List.of());
            if (step.start() == null || branch == null || own.isEmpty()) { steps.add(step); continue; }
            List<Long> line = step.reverse() ? branch.line().reversed() : branch.line();
            int from = line.indexOf(step.start()), to = line.indexOf(step.end());
            if (from < 0 || to <= from) { steps.add(step); continue; }
            List<Placed> kept = new ArrayList<>();
            for (HunterLineBit bit : own) {
                int at = attachIndex(line, from, to, bit.path().getFirst());
                double projected = bit.blocks() * factor;
                boolean fly = projected > radius * BLOCKS_PER_CHUNK;
                log.accept("LINE_BIT branch=" + step.id() + " cells=" + bit.path().size() + " projected=" + Math.round(projected)
                    + " radius=" + Math.round(radius * BLOCKS_PER_CHUNK) + " decision=" + (fly ? "flown" : "covered-by-axis"));
                if (fly) { kept.add(new Placed(bit, at)); flown++; } else covered++;
            }
            kept.sort(Comparator.comparingInt(Placed::at));
            int cursor = from, number = 0;
            for (Placed placed : kept) {
                if (placed.at() > cursor) steps.add(new HunterSelectionPlan.Step(step.id(), step.reverse(), line.get(cursor), line.get(placed.at())));
                cursor = placed.at();
                String id = "bit:" + step.id() + ":" + (++number) + ":" + cursor;
                List<Long> path = placed.bit().path();
                merged.put(id, new HunterTrailMap.Branch(id, step.id(), path, branch.width()));
                merged.put(id + ":back", new HunterTrailMap.Branch(id + ":back", step.id(), path.reversed(), branch.width()));
                steps.add(new HunterSelectionPlan.Step(id, false, path.getFirst(), path.getLast(), path, step.id(), branch.width()));
                steps.add(new HunterSelectionPlan.Step(id + ":back", false, path.getLast(), path.getFirst(), path.reversed(), step.id(), branch.width()));
            }
            if (cursor < to) steps.add(cursor == from ? step : new HunterSelectionPlan.Step(step.id(), step.reverse(), line.get(cursor), line.get(to)));
        }
        log.accept("LINE_BIT_TOTAL flown=" + flown + " covered-by-axis=" + covered + " radiusChunks=" + radius);
        return new Result(new HunterSelectionPlan(plan.dimension(), List.copyOf(steps), plan.index(), plan.vertex(), plan.skipped()), Map.copyOf(merged));
    }

    private static int attachIndex(List<Long> line, int from, int to, long cell) {
        int best = from;
        double distance = Double.POSITIVE_INFINITY;
        for (int at = from; at <= to; at++) {
            double next = HunterPolyline.distance(line.get(at), cell);
            if (next < distance) { distance = next; best = at; }
        }
        return best;
    }
}
