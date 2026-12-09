package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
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

    record Candidate(List<HunterFrontPath.Other> members, int depth, double relative, double lateral) {}

    public record Continuation(List<HunterExit> exits, boolean behind) {
        public static final Continuation NONE = new Continuation(List.of(), false);
    }

    public HunterContinueBeyond(Consumer<String> log) { this.log = log; }

    public Continuation narrow(List<List<HunterFrontPath.Other>> groups, List<HunterExit> open, long here, Double mission, Double branch, Double flown, double look, int midView, LongPredicate wasFlown) {
        List<List<HunterFrontPath.Other>> usable = groups.stream().filter(members -> open.stream().anyMatch(exit -> exit.overlaps(cells(members)))).toList();
        if (usable.isEmpty()) return Continuation.NONE;
        String basis = mission != null ? "mission" : branch != null ? "tangent" : Double.isFinite(look) ? "acquisition" : flown != null ? "flown" : "look";
        double base = mission != null ? mission : branch != null ? branch : Double.isFinite(look) ? look : flown != null ? flown : look;
        List<Candidate> candidates = candidates(usable, here, midView, base);
        List<Candidate> inFront = ahead(candidates, midView);
        boolean fallback = inFront.isEmpty();
        List<Candidate> farAhead = fallback ? unflown(candidates, midView, wasFlown, "out of view") : List.of();
        boolean unflownBehind = fallback && farAhead.isEmpty();
        List<Candidate> ahead = !fallback ? inFront : unflownBehind ? unflown(candidates, midView, wasFlown, "behind") : farAhead;
        String rejected = " rejected=" + (candidates.size() - ahead.size()) + " reason=" + reasons(candidates, midView);
        if (ahead.isEmpty()) {
            note("none:" + usable.size() + rejected, () -> "CONTINUE_NONE ahead=0 others=" + usable.size()
                + " basis=" + basis + " branch=" + degrees(branch) + " flown=" + degrees(flown) + " look=" + degrees(look)
                + " best=" + degrees(candidates.stream().mapToDouble(Candidate::relative).min().orElse(Double.NaN)) + rejected);
            return Continuation.NONE;
        }
        Candidate chosen = ahead.getFirst();
        List<Long> cells = cells(chosen.members());
        List<HunterExit> exits = open.stream().filter(exit -> exit.overlaps(cells)).toList();
        boolean written = note(basis + ":" + exits.stream().map(HunterExit::id).sorted().toList(),
            () -> "CONTINUE_BEYOND" + (fallback ? unflownBehind ? "_BEHIND_UNFLOWN" : "_AHEAD_UNFLOWN" : "") + " basis=" + basis + " branch=" + degrees(branch) + " flown=" + degrees(flown) + " look=" + degrees(look)
            + " chosen=" + degrees(chosen.relative()) + " lateral=" + Math.round(chosen.lateral()) + " depth=" + chosen.depth()
            + " candidates=" + candidates.size() + " ahead=" + ahead.size() + " top3=" + ahead.stream().limit(TOP).map(HunterContinueBeyond::describe).toList()
            + " by_branch=" + under(usable, here, midView, branch) + " by_flown=" + under(usable, here, midView, flown)
            + " by_look=" + under(usable, here, midView, look) + rejected);
        if (written && HunterDiagnostics.on()) log.accept(choice(usable, open, here, midView, base, flown, candidates, chosen));
        return new Continuation(exits, unflownBehind);
    }

    static String choice(List<List<HunterFrontPath.Other>> usable, List<HunterExit> open, long here, int midView, double base, Double flown, List<Candidate> candidates, Candidate chosen) {
        List<Candidate> underFlown = flown == null ? List.of() : candidates(usable, here, midView, flown);
        List<Candidate> aheadFlown = underFlown.isEmpty() ? List.of() : ahead(underFlown, midView);
        int picked = indexOf(candidates, chosen);
        int byFlown = aheadFlown.isEmpty() ? -1 : indexOf(underFlown, aheadFlown.getFirst());
        return "CONTINUE_BEYOND_CHOICE here=" + HunterCell.x(here) + "," + HunterCell.z(here) + " midView=" + midView
            + " chosen=" + identity(usable.get(picked), open, here, midView) + " " + verdicts(candidates.get(picked), underFlown.isEmpty() ? null : underFlown.get(picked), midView)
            + " byFlown=" + (byFlown < 0 ? "none" : identity(usable.get(byFlown), open, here, midView) + " " + verdicts(candidates.get(byFlown), underFlown.get(byFlown), midView));
    }

    private static int indexOf(List<Candidate> candidates, Candidate wanted) {
        for (int index = 0; index < candidates.size(); index++) if (candidates.get(index) == wanted) return index;
        throw new IllegalArgumentException("candidate not in the list");
    }

    private static String identity(List<HunterFrontPath.Other> members, List<HunterExit> open, long here, int midView) {
        HunterFrontPath.Other entry = entry(members);
        long target = target(here, path(entry), midView);
        List<HunterExit> owners = open.stream().filter(exit -> exit.overlaps(cells(members))).toList();
        return "exit=" + owners.stream().map(HunterExit::id).sorted().toList() + " attach=" + owners.stream().map(exit -> HunterExitRegistry.text(exit.attach())).sorted().toList()
            + " target=" + HunterCell.x(target) + "," + HunterCell.z(target);
    }

    private static String verdicts(Candidate underBasis, Candidate underFlown, int midView) {
        return "basis[" + measures(underBasis, midView) + "] flown[" + (underFlown == null ? "na" : measures(underFlown, midView)) + "]";
    }

    static String measures(Candidate candidate, int midView) {
        String rejection = rejection(candidate, midView);
        return "relative=" + degrees(candidate.relative()) + " lateral=" + Math.round(candidate.lateral()) + " depth=" + candidate.depth() + " verdict=" + (rejection == null ? "ahead" : rejection);
    }

    private static HunterFrontPath.Other entry(List<HunterFrontPath.Other> members) {
        return members.stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).orElseThrow();
    }

    static List<Candidate> candidates(List<List<HunterFrontPath.Other>> usable, long here, int midView, double base) {
        List<Candidate> candidates = new ArrayList<>();
        for (List<HunterFrontPath.Other> members : usable) {
            HunterFrontPath.Other entry = entry(members);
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

    static List<Candidate> unflown(List<Candidate> candidates, int midView, LongPredicate wasFlown, String reason) {
        return candidates.stream().filter(candidate -> reason.equals(rejection(candidate, midView)) && candidate.members().stream().noneMatch(member -> wasFlown.test(member.cell())))
            .sorted(Comparator.comparingInt(Candidate::depth).thenComparingDouble(Candidate::relative).thenComparingDouble(Candidate::lateral)).toList();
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

    private boolean note(String key, Supplier<String> line) {
        if (key.equals(logged)) return false;
        logged = key;
        log.accept(line.get());
        return true;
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
        long target = target(here, path, midView);
        return Math.atan2(HunterCell.z(target) - HunterCell.z(here), HunterCell.x(target) - HunterCell.x(here));
    }

    private static long target(long here, List<Long> path, int midView) {
        long target = path.getLast();
        for (long cell : path) {
            if (HunterFrontPath.cellsApart(cell, here) >= midView) {
                target = cell;
                break;
            }
        }
        return target;
    }
}
