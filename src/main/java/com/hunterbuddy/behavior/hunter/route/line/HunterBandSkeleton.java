package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class HunterBandSkeleton {
    public record Leg(HunterRouteKind kind, List<double[]> points, double yield) {}

    public record Route(List<Leg> legs, List<Leg> pruned, double trunkYield, List<String> notes) {}

    private enum Kind { LOOP, ARM }

    private record Attachment(Set<Integer> component, Map<Integer, Integer> contacts, int first, int last) {}

    private record Insertion(int first, int last, Kind kind, List<Integer> path, List<Insertion> inner) {}

    private static final int SMOOTH_RADIUS = 2;
    private static final int CONTACT_GAP = 2;

    private final HunterBandMask band;
    private final SkeletonGraph graph;
    private final double[] distance;
    private final SkeletonCoverage coverage;
    private final SkeletonShortcut shortcut;
    private final int width;
    private final List<Leg> pruned = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    private HunterBandSkeleton(HunterBandMask band, boolean[] thin, double[] distance, double view) {
        this.band = band;
        this.distance = distance;
        this.width = band.width();
        this.graph = new SkeletonGraph(thin, band.width(), band.height());
        this.coverage = new SkeletonCoverage(band, distance, view);
        this.shortcut = new SkeletonShortcut(band);
    }

    public static Route of(HunterBandMask band, long hint, double view) {
        double[] distance = band.distanceToOutside();
        return new HunterBandSkeleton(band, SkeletonThinning.thin(band, distance), distance, view).build(hint);
    }

    private Route build(long hint) {
        int near = nearestSkeleton(hint);
        if (near < 0) return straight(hint);
        Set<Integer> every = graph.every();
        int a = graph.farthest(near, every), b = graph.farthest(a, every);
        double toA = Math.hypot(a % width - near % width, a / width - near / width), toB = Math.hypot(b % width - near % width, b / width - near / width);
        List<Integer> trunk = toA <= toB ? graph.path(a, b, every) : graph.path(b, a, every);
        coverage.cover(trunk);
        double trunkLength = graph.length(trunk);
        double trunkYield = trunkLength == 0 ? 0 : coverage.cells() / trunkLength;
        Set<Integer> pool = new HashSet<>(every);
        pool.removeAll(trunk);
        List<Insertion> insertions = insertionsOn(trunk, pool, trunkYield);
        return new Route(assemble(trunk, insertions, HunterRouteKind.TRUNK), List.copyOf(pruned), trunkYield, List.copyOf(notes));
    }

    private Route straight(long hint) {
        double[] point = {HunterCell.x(hint) + 0.5, HunterCell.z(hint) + 0.5};
        return new Route(List.of(new Leg(HunterRouteKind.TRUNK, List.of(point), 0)), List.of(), 0, List.of());
    }

    private List<Integer> rejoin(List<Integer> host, int at, List<Integer> arm) {
        return shortcut.from(arm, host, at);
    }

    private List<double[]> centres(List<Integer> path) {
        List<double[]> points = new ArrayList<>();
        for (int pixel : path) points.add(new double[] {pixel % width + band.minX() + 0.5, pixel / width + band.minZ() + 0.5});
        return points;
    }

    private List<Insertion> insertionsOn(List<Integer> host, Set<Integer> pool, double trunkYield) {
        Map<Integer, Integer> hostIndex = new HashMap<>();
        for (int at = 0; at < host.size(); at++) hostIndex.putIfAbsent(host.get(at), at);
        List<Insertion> found = new ArrayList<>();
        for (Set<Integer> component : graph.components(pool)) {
            Map<Integer, Integer> contacts = new HashMap<>();
            for (int pixel : component) for (int next : graph.neighbours(pixel)) {
                Integer at = hostIndex.get(next);
                if (at != null) contacts.merge(pixel, at, Math::min);
            }
            if (contacts.isEmpty()) continue;
            int first = Collections.min(contacts.values()), last = Collections.max(contacts.values());
            Attachment attachment = new Attachment(component, contacts, first, last);
            Insertion insertion = last - first > CONTACT_GAP ? loop(host, attachment, trunkYield) : arm(host, attachment, trunkYield);
            if (insertion != null) found.add(insertion);
        }
        return found;
    }

    private Insertion loop(List<Integer> host, Attachment attachment, double trunkYield) {
        Set<Integer> component = attachment.component();
        int first = attachment.first(), last = attachment.last();
        int a = pixelAt(attachment.contacts(), first), b = pixelAt(attachment.contacts(), last);
        List<Integer> path = new ArrayList<>();
        path.add(host.get(first));
        path.addAll(graph.path(a, b, component));
        path.add(host.get(last));
        Set<Integer> rest = new HashSet<>(component);
        rest.removeAll(path);
        notes.add(String.format(Locale.ROOT, "LINE_LOOP from=%d to=%d length=%.1f", first, last, graph.length(path)));
        coverage.cover(path);
        return new Insertion(first, last, Kind.LOOP, path, insertionsOn(path, rest, trunkYield));
    }

    private static int pixelAt(Map<Integer, Integer> contacts, int position) {
        return contacts.entrySet().stream().filter(entry -> entry.getValue() == position).findFirst().orElseThrow().getKey();
    }

    private Insertion arm(List<Integer> host, Attachment attachment, double trunkYield) {
        Set<Integer> component = attachment.component();
        int at = attachment.first();
        int anchor = pixelAt(attachment.contacts(), at);
        int far = graph.farthest(anchor, component);
        List<Integer> spine = new ArrayList<>();
        spine.add(host.get(at));
        spine.addAll(graph.path(anchor, far, component));
        double length = graph.length(spine);
        double gain = length == 0 ? 0 : coverage.fresh(spine) / (2 * length);
        double radius = distance[host.get(at)];
        boolean kept = length - radius > radius;
        notes.add(String.format(Locale.ROOT, "LINE_BRANCH %s length=%.1f radius=%.1f beyondTheBody=%.1f pixels=%d yield=%.2f trunkYield=%.2f",
            kept ? "kept" : "pruned", length, radius, length - radius, component.size(), gain, trunkYield));
        if (!kept) {
            pruned.add(new Leg(HunterRouteKind.FORTH, smooth(spine), gain));
            return null;
        }
        coverage.cover(spine);
        Set<Integer> rest = new HashSet<>(component);
        rest.removeAll(spine);
        return new Insertion(at, at, Kind.ARM, spine, insertionsOn(spine, rest, trunkYield));
    }

    private List<Leg> assemble(List<Integer> host, List<Insertion> insertions, HunterRouteKind kind) {
        List<Insertion> sorted = new ArrayList<>(insertions);
        sorted.sort(Comparator.comparingInt(Insertion::first));
        List<Leg> legs = new ArrayList<>();
        int at = 0, index = 0;
        while (index < sorted.size()) {
            Insertion insertion = sorted.get(index++);
            plain(legs, host.subList(at, insertion.first() + 1), kind);
            at = insertion.first();
            if (insertion.kind() == Kind.ARM) {
                legs.addAll(assemble(insertion.path(), insertion.inner(), HunterRouteKind.FORTH));
                List<Integer> rejoin = rejoin(host, at, insertion.path());
                if (rejoin == null) {
                    plain(legs, reversed(insertion.path()), HunterRouteKind.BACK);
                } else {
                    legs.add(new Leg(HunterRouteKind.SHORTCUT, centres(rejoin), 0));
                    at++;
                }
                continue;
            }
            List<Insertion> onSide = new ArrayList<>();
            List<Insertion> crossing = new ArrayList<>();
            while (index < sorted.size() && sorted.get(index).first() <= insertion.last()) {
                Insertion inside = sorted.get(index++);
                if (inside.kind() == Kind.LOOP && inside.last() > insertion.last()) {
                    notes.add(String.format(Locale.ROOT, "LINE_LOOP_CROSSED from=%d to=%d flown out and back", inside.first(), inside.last()));
                    crossing.add(new Insertion(inside.first() - insertion.first(), inside.first() - insertion.first(), Kind.ARM, inside.path(), inside.inner()));
                } else onSide.add(shifted(inside, insertion.first(), insertion.last()));
            }
            if (!crossing.isEmpty()) onSide.addAll(crossing);
            List<Integer> side = host.subList(insertion.first(), insertion.last() + 1);
            if (insertion.last() == host.size() - 1) {
                legs.addAll(assemble(side, onSide, kind));
                Insertion flipped = flipped(insertion);
                legs.addAll(assemble(flipped.path(), flipped.inner(), HunterRouteKind.LOOP));
            } else {
                legs.addAll(assemble(insertion.path(), insertion.inner(), HunterRouteKind.LOOP));
                if (!onSide.isEmpty()) {
                    plain(legs, reversed(side), HunterRouteKind.REFLOWN);
                    legs.addAll(assemble(side, onSide, kind));
                }
            }
            at = insertion.last();
        }
        if (at < host.size() - 1 || legs.isEmpty()) plain(legs, host.subList(at, host.size()), kind);
        return legs;
    }

    private void plain(List<Leg> legs, List<Integer> path, HunterRouteKind kind) {
        if (path.size() >= 2 || legs.isEmpty()) legs.add(new Leg(kind, smooth(path), 0));
    }

    private static List<Integer> reversed(List<Integer> path) {
        List<Integer> copy = new ArrayList<>(path);
        Collections.reverse(copy);
        return copy;
    }

    private static Insertion shifted(Insertion insertion, int from, int to) {
        return new Insertion(insertion.first() - from, Math.min(insertion.last(), to) - from, insertion.kind(), insertion.path(), insertion.inner());
    }

    private static Insertion flipped(Insertion insertion) {
        List<Insertion> inner = new ArrayList<>();
        int size = insertion.path().size();
        for (Insertion sub : insertion.inner()) inner.add(sub.kind() == Kind.ARM ? new Insertion(size - 1 - sub.first(), size - 1 - sub.last(), sub.kind(), sub.path(), sub.inner())
            : new Insertion(size - 1 - sub.last(), size - 1 - sub.first(), sub.kind(), reversed(sub.path()), sub.inner()));
        return new Insertion(insertion.first(), insertion.last(), insertion.kind(), reversed(insertion.path()), inner);
    }

    private int nearestSkeleton(long cell) {
        int x = HunterCell.x(cell) - band.minX(), z = HunterCell.z(cell) - band.minZ(), best = -1;
        double nearest = Double.MAX_VALUE;
        for (int at = 0; at < width * band.height(); at++) {
            if (!graph.has(at)) continue;
            double d = Math.hypot(at % width - x, at / width - z);
            if (d < nearest) {
                nearest = d;
                best = at;
            }
        }
        return best;
    }

    private List<double[]> smooth(List<Integer> path) {
        List<double[]> points = new ArrayList<>();
        for (int pixel : path) points.add(new double[] {pixel % width + band.minX() + 0.5, pixel / width + band.minZ() + 0.5});
        List<double[]> out = new ArrayList<>();
        for (int at = 0; at < points.size(); at++) {
            int from = Math.max(0, at - SMOOTH_RADIUS), to = Math.min(points.size() - 1, at + SMOOTH_RADIUS);
            double x = 0, z = 0;
            for (int index = from; index <= to; index++) {
                x += points.get(index)[0];
                z += points.get(index)[1];
            }
            out.add(at == 0 || at == points.size() - 1 ? points.get(at) : new double[] {x / (to - from + 1), z / (to - from + 1)});
        }
        return out;
    }
}
