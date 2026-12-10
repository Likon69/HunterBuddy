package com.hunterbuddy.behavior.hunter.perception.signals;

import java.util.List;

public final class HunterLavaStopJudgment {
    public record Rules(int previous, int minJudged, int minStop, double factor, int minHeight) {}

    public record Verdict(boolean stop, int suspended, double medianFall) {}

    private HunterLavaStopJudgment() {}

    public static Verdict judge(HunterLavaColumns.Counts here, List<HunterLavaColumns.Counts> previous, Rules rules) {
        List<Integer> falls = previous.stream().filter(counts -> counts.suspended() > 0).map(HunterLavaColumns.Counts::suspendedFall).sorted().toList();
        double median = median(falls);
        boolean judged = fullyArrived(here) && previous.size() >= rules.previous() && falls.size() >= rules.minJudged();
        return new Verdict(judged && taller(here.arrivedHeight(), median, rules) && falls.size() >= rules.minStop(), falls.size(), median);
    }

    private static boolean fullyArrived(HunterLavaColumns.Counts counts) { return counts.arrived() > 0 && counts.suspended() == 0; }

    private static boolean taller(int height, double median, Rules rules) {
        return height > median && height >= rules.factor() * median && height >= rules.minHeight();
    }

    private static double median(List<Integer> sorted) {
        if (sorted.isEmpty()) return 0;
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2.0;
    }
}
