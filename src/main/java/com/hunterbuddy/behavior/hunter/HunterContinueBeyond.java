package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

final class HunterContinueBeyond {
    private final Consumer<String> log;

    private record Candidate(List<HunterFrontPath.Other> members, int depth, double relative) {}

    HunterContinueBeyond(Consumer<String> log) { this.log = log; }

    List<HunterExit> narrow(List<List<HunterFrontPath.Other>> groups, List<HunterExit> open, long here, double followed, String source, int midView, double angle) {
        List<List<HunterFrontPath.Other>> usable = groups.stream().filter(members -> open.stream().anyMatch(exit -> exit.overlaps(cells(members)))).toList();
        boolean single = usable.size() == 1;
        List<Candidate> candidates = new ArrayList<>();
        for (List<HunterFrontPath.Other> members : usable) {
            HunterFrontPath.Other entry = members.stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).orElseThrow();
            double relative = Math.abs(Math.IEEEremainder(heading(here, path(entry), midView) - followed, 2 * Math.PI));
            if (single || relative <= angle) candidates.add(new Candidate(members, entry.depth(), relative));
        }
        Candidate chosen = candidates.stream().min(Comparator.comparingInt(Candidate::depth)).orElse(null);
        if (chosen == null) return List.of();
        log.accept("CONTINUE_BEYOND chosen=" + Math.round(Math.toDegrees(chosen.relative())) + " source=" + source
            + " depth=" + chosen.depth() + " candidates=" + candidates.size() + " groups=" + groups.size() + " usable=" + usable.size() + " reason=" + (single ? "single" : "aligned"));
        List<Long> cells = cells(chosen.members());
        return open.stream().filter(exit -> exit.overlaps(cells)).toList();
    }

    private static List<Long> cells(List<HunterFrontPath.Other> members) {
        return members.stream().map(HunterFrontPath.Other::cell).toList();
    }

    static String degrees(long here, List<Long> path, int midView, double followed) {
        if (path.isEmpty()) return "unknown";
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
