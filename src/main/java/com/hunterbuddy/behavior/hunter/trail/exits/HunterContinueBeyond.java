package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

public final class HunterContinueBeyond {
    private static final int TOP = 3;
    private final Consumer<String> log;
    private String logged = "";

    private record Candidate(List<HunterFrontPath.Other> members, int depth, double relative, double lateral) {}

    public HunterContinueBeyond(Consumer<String> log) { this.log = log; }

    public List<HunterExit> narrow(List<List<HunterFrontPath.Other>> groups, List<HunterExit> open, long here, Double branch, Double flown, double look, int midView, LongPredicate wasFlown) {
        List<List<HunterFrontPath.Other>> usable = groups.stream().filter(members -> open.stream().anyMatch(exit -> exit.overlaps(cells(members)))).toList();
        if (usable.isEmpty()) return List.of();
        String basis = branch != null ? "tangent" : Double.isFinite(look) ? "acquisition" : flown != null ? "flown" : "look";
        double base = branch != null ? branch : Double.isFinite(look) ? look : flown != null ? flown : look;
        List<Candidate> candidates = candidates(usable, here, midView, base);
        List<Candidate> inFront = ahead(candidates, midView);
        boolean unflownBehind = inFront.isEmpty();
        List<Candidate> ahead = unflownBehind ? unflownBehind(candidates, midView, wasFlown) : inFront;
        String rejected = " rejected=" + (candidates.size() - ahead.size()) + " reason=" + reasons(candidates, midView);
        if (ahead.isEmpty()) {
            note("none:" + usable.size() + rejected, () -> "CONTINUE_NONE ahead=0 others=" + usable.size()
                + " basis=" + basis + " branch=" + degrees(branch) + " flown=" + degrees(flown) + " look=" + degrees(look)
                + " best=" + degrees(candidates.stream().mapToDouble(Candidate::relative).min().orElse(Double.NaN)) + rejected);
            return List.of();
        }
        Candidate chosen = ahead.getFirst();
        List<Long> cells = cells(chosen.members());
        List<HunterExit> exits = open.stream().filter(exit -> exit.overlaps(cells)).toList();
        note(basis + ":" + exits.stream().map(HunterExit::id).sorted().toList(),
            () -> "CONTINUE_BEYOND" + (unflownBehind ? "_BEHIND_UNFLOWN" : "") + " basis=" + basis + " branch=" + degrees(branch) + " flown=" + degrees(flown) + " look=" + degrees(look)
            + " chosen=" + degrees(chosen.relative()) + " lateral=" + Math.round(chosen.lateral()) + " depth=" + chosen.depth()
            + " candidates=" + candidates.size() + " ahead=" + ahead.size() + " top3=" + ahead.stream().limit(TOP).map(HunterContinueBeyond::describe).toList()
            + " by_branch=" + under(usable, here, midView, branch) + " by_flown=" + under(usable, here, midView, flown)
            + " by_look=" + under(usable, here, midView, look) + rejected);
        return exits;
    }

    private static List<Candidate> candidates(List<List<HunterFrontPath.Other>> usable, long here, int midView, double base) {
        List<Candidate> candidates = new ArrayList<>();
        for (List<HunterFrontPath.Other> members : usable) {
            HunterFrontPath.Other entry = members.stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).orElseThrow();
            double relative = Math.abs(Math.IEEEremainder(heading(here, path(entry), midView) - base, 2 * Math.PI));
            double lateral = Math.abs((HunterCell.z(entry.cell()) - HunterCell.z(here)) * Math.cos(base) - (HunterCell.x(entry.cell()) - HunterCell.x(here)) * Math.sin(base));
            candidates.add(new Candidate(members, entry.depth(), relative, lateral));
        }
        return candidates;
    }

    private static List<Candidate> ahead(List<Candidate> candidates, int midView) {
        return candidates.stream().filter(candidate -> rejection(candidate, midView) == null)
            .sorted(Comparator.comparingDouble(Candidate::relative).thenComparingDouble(Candidate::lateral).thenComparingInt(Candidate::depth)).toList();
    }

    private static List<Candidate> unflownBehind(List<Candidate> candidates, int midView, LongPredicate wasFlown) {
        return candidates.stream().filter(candidate -> "behind".equals(rejection(candidate, midView)) && candidate.members().stream().noneMatch(member -> wasFlown.test(member.cell())))
            .sorted(Comparator.comparingDouble(Candidate::relative).thenComparingDouble(Candidate::lateral).thenComparingInt(Candidate::depth)).toList();
    }

    private static String rejection(Candidate candidate, int midView) {
        if (!(candidate.relative() < Math.PI / 2)) return "behind";
        return candidate.depth() > 4 * midView ? "out of view" : null;
    }

    private static String reasons(List<Candidate> candidates, int midView) {
        List<String> present = new ArrayList<>();
        for (String reason : List.of("behind", "out of view")) {
            if (candidates.stream().anyMatch(candidate -> reason.equals(rejection(candidate, midView)))) present.add(reason);
        }
        return present.isEmpty() ? "none" : String.join(",", present);
    }

    private static String under(List<List<HunterFrontPath.Other>> usable, long here, int midView, Double base) {
        if (base == null) return "na";
        List<Candidate> ahead = ahead(candidates(usable, here, midView, base), midView);
        return ahead.isEmpty() ? "na" : describe(ahead.getFirst());
    }

    private static String describe(Candidate candidate) {
        return degrees(candidate.relative()) + "/" + Math.round(candidate.lateral()) + "/" + candidate.depth();
    }

    private void note(String key, Supplier<String> line) {
        if (key.equals(logged)) return;
        logged = key;
        log.accept(line.get());
    }

    private static String degrees(Double radians) {
        return radians == null ? "na" : String.valueOf(Math.round(Math.toDegrees(radians)));
    }

    private static List<Long> cells(List<HunterFrontPath.Other> members) {
        return members.stream().map(HunterFrontPath.Other::cell).toList();
    }

    public static String degrees(long here, List<Long> path, int midView, double followed) {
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
