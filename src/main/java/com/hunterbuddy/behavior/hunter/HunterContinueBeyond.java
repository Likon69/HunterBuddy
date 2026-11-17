package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

final class HunterContinueBeyond {
    private final Consumer<String> log;

    private record Candidate(List<HunterFrontPath.Other> members, int depth, double relative) {}

    HunterContinueBeyond(Consumer<String> log) { this.log = log; }

    List<HunterExit> narrow(List<List<HunterFrontPath.Other>> groups, List<HunterExit> open, long here, Double followed, int midView, double angle) {
        boolean single = groups.size() == 1;
        List<Candidate> candidates = new ArrayList<>();
        for (List<HunterFrontPath.Other> members : groups) {
            HunterFrontPath.Other entry = members.stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).orElseThrow();
            double relative = followed == null ? Double.NaN : Math.abs(Math.IEEEremainder(heading(here, path(entry), midView) - followed, 2 * Math.PI));
            if (single || relative <= angle) candidates.add(new Candidate(members, entry.depth(), relative));
        }
        Candidate chosen = candidates.stream().min(Comparator.comparingInt(Candidate::depth)).orElse(null);
        if (chosen == null) return List.of();
        log.accept("CONTINUE_BEYOND chosen=" + (Double.isNaN(chosen.relative()) ? "unknown" : Math.round(Math.toDegrees(chosen.relative())))
            + " depth=" + chosen.depth() + " candidates=" + candidates.size() + " groups=" + groups.size() + " reason=" + (single ? "single" : "aligned"));
        List<Long> cells = chosen.members().stream().map(HunterFrontPath.Other::cell).toList();
        return open.stream().filter(exit -> exit.overlaps(cells)).toList();
    }

    static String degrees(long here, List<Long> path, int midView, Double followed) {
        if (followed == null || path.isEmpty()) return "unknown";
        return String.valueOf(Math.round(Math.toDegrees(Math.abs(Math.IEEEremainder(heading(here, path, midView) - followed, 2 * Math.PI)))));
    }

    private static List<Long> path(HunterFrontPath.Other other) {
        List<Long> path = new ArrayList<>(other.backbone().reversed());
        path.addAll(other.fragment());
        return path;
    }

    private static double heading(long here, List<Long> path, int midView) {
        if (path.isEmpty()) return Double.NaN;
        long target = path.getLast();
        for (long cell : path) {
            if (HunterFrontPath.cellsApart(cell, here) >= midView) {
                target = cell;
                break;
            }
        }
        return Math.atan2(HunterCell.z(target) - HunterCell.z(here), HunterCell.x(target) - HunterCell.x(here));
    }
}
