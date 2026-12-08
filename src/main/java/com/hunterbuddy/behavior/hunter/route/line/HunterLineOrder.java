package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;

public final class HunterLineOrder {
    static final int EXACT_SECTIONS = 12;

    private HunterLineOrder() {}

    static List<HunterLineTrack> exact(List<HunterLineTrack> sections, double x, double z) {
        int count = sections.size();
        int states = 1 << count;
        double[][] cost = new double[states][2 * count];
        int[][] previous = new int[states][2 * count];
        for (double[] row : cost) java.util.Arrays.fill(row, Double.POSITIVE_INFINITY);
        for (int section = 0; section < count; section++) for (int flip = 0; flip < 2; flip++) {
            cost[1 << section][2 * section + flip] = Math.hypot(HunterCell.x(head(sections.get(section), flip)) - x, HunterCell.z(head(sections.get(section), flip)) - z);
            previous[1 << section][2 * section + flip] = -1;
        }
        for (int mask = 1; mask < states; mask++) for (int last = 0; last < 2 * count; last++) {
            double here = cost[mask][last];
            if (here == Double.POSITIVE_INFINITY) continue;
            long tail = head(sections.get(last / 2), 1 - last % 2);
            for (int next = 0; next < count; next++) {
                if ((mask & (1 << next)) != 0) continue;
                for (int flip = 0; flip < 2; flip++) {
                    double total = here + Math.hypot(HunterCell.x(head(sections.get(next), flip)) - HunterCell.x(tail), HunterCell.z(head(sections.get(next), flip)) - HunterCell.z(tail));
                    int key = mask | (1 << next);
                    if (total < cost[key][2 * next + flip]) {
                        cost[key][2 * next + flip] = total;
                        previous[key][2 * next + flip] = last;
                    }
                }
            }
        }
        int full = states - 1, best = 0;
        for (int last = 1; last < 2 * count; last++) if (cost[full][last] < cost[full][best]) best = last;
        List<HunterLineTrack> ordered = new ArrayList<>();
        int mask = full, state = best;
        while (state >= 0) {
            HunterLineTrack section = sections.get(state / 2);
            ordered.add(state % 2 == 0 ? section : reversed(section));
            int before = previous[mask][state];
            mask &= ~(1 << (state / 2));
            state = before;
        }
        java.util.Collections.reverse(ordered);
        return List.copyOf(ordered);
    }

    private static long head(HunterLineTrack section, int flip) { return flip == 0 ? section.vertices().getFirst() : section.vertices().getLast(); }


    public static int starts(List<HunterLineTrack> tracks) { return (int) tracks.stream().filter(track -> !track.vertices().isEmpty()).count() * 2; }

    public static List<HunterLineTrack> of(List<HunterLineTrack> tracks, double x, double z) {
        List<HunterLineTrack> sections = tracks.stream().filter(track -> !track.vertices().isEmpty()).toList();
        if (sections.size() == 1) return List.of(nearerEndFirst(sections.getFirst(), x, z));
        if (sections.size() < 2) return sections;
        if (sections.size() <= EXACT_SECTIONS) return exact(sections, x, z);
        List<HunterLineTrack> best = greedy(sections, x, z);
        double bestTotal = total(best, x, z);
        for (HunterLineTrack track : sections) {
            for (long end : new long[] {track.vertices().getFirst(), track.vertices().getLast()}) {
                List<HunterLineTrack> sequence = greedy(sections, HunterCell.x(end), HunterCell.z(end));
                double next = Math.hypot(HunterCell.x(end) - x, HunterCell.z(end) - z) + total(sequence, HunterCell.x(end), HunterCell.z(end));
                if (next < bestTotal - 1e-9) {
                    best = sequence;
                    bestTotal = next;
                }
            }
        }
        for (List<HunterLineTrack> candidate : skeletonOrders(sections)) {
            if (total(candidate, x, z) < total(best, x, z)) best = candidate;
        }
        return best;
    }

    private static List<List<HunterLineTrack>> skeletonOrders(List<HunterLineTrack> sections) {
        List<HunterLineTrack> backwards = new ArrayList<>();
        for (int at = sections.size() - 1; at >= 0; at--) backwards.add(reversed(sections.get(at)));
        return List.of(sections, List.copyOf(backwards));
    }

    private static double total(List<HunterLineTrack> sequence, double x, double z) {
        double total = 0;
        double[] at = {x, z};
        for (HunterLineTrack track : sequence) {
            if (track.vertices().isEmpty()) continue;
            total += Math.hypot(HunterCell.x(track.vertices().getFirst()) - at[0], HunterCell.z(track.vertices().getFirst()) - at[1]);
            at[0] = HunterCell.x(track.vertices().getLast());
            at[1] = HunterCell.z(track.vertices().getLast());
        }
        return total;
    }

    private static List<HunterLineTrack> greedy(List<HunterLineTrack> tracks, double x, double z) {
        List<HunterLineTrack> rest = new ArrayList<>(tracks);
        List<HunterLineTrack> result = new ArrayList<>();
        double[] at = {x, z};
        while (!rest.isEmpty()) {
            HunterLineTrack best = null;
            boolean reverse = false;
            double distance = Double.POSITIVE_INFINITY;
            for (HunterLineTrack track : rest) {
                if (track.vertices().isEmpty()) continue;
                double head = Math.hypot(HunterCell.x(track.vertices().getFirst()) - at[0], HunterCell.z(track.vertices().getFirst()) - at[1]);
                double tail = Math.hypot(HunterCell.x(track.vertices().getLast()) - at[0], HunterCell.z(track.vertices().getLast()) - at[1]);
                if (Math.min(head, tail) >= distance) continue;
                distance = Math.min(head, tail);
                best = track;
                reverse = tail < head;
            }
            if (best == null) {
                result.addAll(rest);
                break;
            }
            HunterLineTrack next = reverse ? reversed(best) : best;
            result.add(next);
            rest.remove(best);
            at[0] = HunterCell.x(next.vertices().getLast());
            at[1] = HunterCell.z(next.vertices().getLast());
        }
        return List.copyOf(result);
    }

    private static HunterLineTrack nearerEndFirst(HunterLineTrack section, double x, double z) {
        double head = Math.hypot(HunterCell.x(section.vertices().getFirst()) - x, HunterCell.z(section.vertices().getFirst()) - z);
        double tail = Math.hypot(HunterCell.x(section.vertices().getLast()) - x, HunterCell.z(section.vertices().getLast()) - z);
        return tail < head ? reversed(section) : section;
    }

    private static HunterLineTrack reversed(HunterLineTrack track) { return new HunterLineTrack(track.id(), track.cells(), track.vertices().reversed(), track.reachable(),
        HunterRouteKind.reversedPath(track.kinds()), track.detour()); }

    static String describe(List<HunterLineTrack> ordered, List<HunterLineTrack> planned, HunterGroundPoint entry, long millis) {
        double x = entry.x(), z = entry.z();
        List<String> steps = new ArrayList<>();
        double[] at = {x, z};
        long longest = 0;
        for (HunterLineTrack track : ordered) {
            List<Long> vertices = track.vertices();
            boolean reversed = planned.stream().noneMatch(known -> known.vertices().equals(vertices));
            long link = Math.round(Math.hypot(HunterCell.x(vertices.getFirst()) - at[0], HunterCell.z(vertices.getFirst()) - at[1]));
            longest = Math.max(longest, link);
            steps.add(track.id() + ":" + (reversed ? "reverse" : "forward") + " link=" + link);
            at[0] = HunterCell.x(vertices.getLast());
            at[1] = HunterCell.z(vertices.getLast());
        }
        return "LINE_ORDER entry=" + Math.round(x) + "," + Math.round(z) + " pieces=" + steps + " return=" + longest + " tried=" + starts(planned) + " ms=" + millis;
    }
}
