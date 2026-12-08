package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandDistance;
import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

public final class HunterBandSkeleton {
    public record Leg(HunterRouteKind kind, List<double[]> points, double yield) {}

    public record Route(List<Leg> legs, List<Leg> pruned, List<String> notes) {}

    private enum Kind { LOOP, ARM }

    private record Attachment(LongSet component, Long2IntOpenHashMap contacts, int first, int last) {}

    private record Insertion(int first, int last, Kind kind, LongList path, List<Insertion> inner) {}

    private static final int SMOOTH_RADIUS = 2;
    private static final int CONTACT_GAP = 2;

    private final HunterBandMask band;
    private final SkeletonGraph graph;
    private final HunterBandDistance distance;
    private final SkeletonCoverage coverage;
    private final List<Leg> pruned = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    private HunterBandSkeleton(HunterBandMask band, LongOpenHashSet thin, HunterBandDistance distance, double view) {
        this.band = band;
        this.distance = distance;
        this.graph = new SkeletonGraph(thin);
        this.coverage = new SkeletonCoverage(band, distance, view);
    }

    public static Route of(HunterBandMask band, long hint, double view) {
        HunterBandDistance distance = HunterBandDistance.of(band);
        return new HunterBandSkeleton(band, SkeletonThinning.thin(band, distance), distance, view).build(hint);
    }

    private Route build(long hint) {
        if (graph.isEmpty()) return straight(hint);
        long near = nearestSkeleton(hint);
        LongOpenHashSet every = graph.every();
        long a = graph.farthest(near, every), b = graph.farthest(a, every);
        LongList trunk = distanceBetween(a, near) <= distanceBetween(b, near) ? graph.path(a, b, every) : graph.path(b, a, every);
        coverage.cover(trunk);
        LongOpenHashSet pool = graph.every();
        pool.removeAll((LongCollection) trunk);
        List<Insertion> insertions = insertionsOn(trunk, pool);
        return new Route(assemble(trunk, insertions, HunterRouteKind.TRUNK), List.copyOf(pruned), List.copyOf(notes));
    }

    private static double distanceBetween(long a, long b) {
        return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b));
    }

    private Route straight(long hint) {
        double[] point = {HunterCell.x(hint) + 0.5, HunterCell.z(hint) + 0.5};
        return new Route(List.of(new Leg(HunterRouteKind.TRUNK, List.of(point), 0)), List.of(), List.of());
    }

    private List<Insertion> insertionsOn(LongList host, LongSet pool) {
        Long2IntOpenHashMap hostIndex = new Long2IntOpenHashMap();
        hostIndex.defaultReturnValue(-1);
        for (int at = 0; at < host.size(); at++) hostIndex.putIfAbsent(host.getLong(at), at);
        List<Insertion> found = new ArrayList<>();
        for (LongSet component : graph.components(pool)) {
            Long2IntOpenHashMap contacts = contactsOf(component, hostIndex);
            if (contacts.isEmpty()) continue;
            Attachment attachment = new Attachment(component, contacts, lowest(contacts), highest(contacts));
            Insertion insertion = attachment.last() - attachment.first() > CONTACT_GAP ? loop(host, attachment) : arm(host, attachment);
            if (insertion != null) found.add(insertion);
        }
        return found;
    }

    private static int lowest(Long2IntOpenHashMap contacts) {
        int lowest = Integer.MAX_VALUE;
        for (int at : contacts.values()) lowest = Math.min(lowest, at);
        return lowest;
    }

    private static int highest(Long2IntOpenHashMap contacts) {
        int highest = Integer.MIN_VALUE;
        for (int at : contacts.values()) highest = Math.max(highest, at);
        return highest;
    }

    private Long2IntOpenHashMap contactsOf(LongSet component, Long2IntOpenHashMap hostIndex) {
        Long2IntOpenHashMap contacts = new Long2IntOpenHashMap();
        for (long pixel : component) for (long next : graph.neighbours(pixel)) {
            int at = hostIndex.get(next);
            if (at >= 0) contacts.put(pixel, Math.min(at, contacts.getOrDefault(pixel, at)));
        }
        return contacts;
    }

    private Insertion loop(LongList host, Attachment attachment) {
        LongSet component = attachment.component();
        int first = attachment.first(), last = attachment.last();
        long a = pixelAt(attachment.contacts(), first), b = pixelAt(attachment.contacts(), last);
        LongArrayList path = new LongArrayList();
        path.add(host.getLong(first));
        path.addAll(graph.path(a, b, component));
        path.add(host.getLong(last));
        LongOpenHashSet rest = new LongOpenHashSet(component);
        rest.removeAll((LongCollection) path);
        notes.add(String.format(Locale.ROOT, "LINE_LOOP from=%d to=%d length=%.1f", first, last, graph.length(path)));
        coverage.cover(path);
        return new Insertion(first, last, Kind.LOOP, path, insertionsOn(path, rest));
    }

    private static long pixelAt(Long2IntOpenHashMap contacts, int position) {
        long found = 0;
        boolean any = false;
        for (Long2IntMap.Entry entry : contacts.long2IntEntrySet()) {
            if (entry.getIntValue() != position || any && HunterBandMask.ROW_MAJOR.compare(entry.getLongKey(), found) >= 0) continue;
            found = entry.getLongKey();
            any = true;
        }
        return found;
    }

    private Insertion arm(LongList host, Attachment attachment) {
        LongSet component = attachment.component();
        int at = attachment.first();
        long anchor = pixelAt(attachment.contacts(), at);
        long far = graph.farthest(anchor, component);
        LongArrayList spine = new LongArrayList();
        spine.add(host.getLong(at));
        spine.addAll(graph.path(anchor, far, component));
        double length = graph.length(spine);
        double gain = length == 0 ? 0 : coverage.fresh(spine) / (2 * length);
        double radius = distance.at(host.getLong(at));
        boolean kept = length - radius > radius;
        if (!kept) {
            pruned.add(new Leg(HunterRouteKind.FORTH, smooth(spine), gain));
            return null;
        }
        coverage.cover(spine);
        LongOpenHashSet rest = new LongOpenHashSet(component);
        rest.removeAll((LongCollection) spine);
        return new Insertion(at, at, Kind.ARM, spine, insertionsOn(spine, rest));
    }

    private List<Leg> assemble(LongList host, List<Insertion> insertions, HunterRouteKind kind) {
        Deque<Insertion> queue = new ArrayDeque<>(insertions.stream().sorted(Comparator.comparingInt(Insertion::first)).toList());
        List<Leg> legs = new ArrayList<>();
        int at = 0;
        while (!queue.isEmpty()) {
            Insertion insertion = queue.poll();
            plain(legs, host.subList(at, insertion.first() + 1), kind);
            at = insertion.first();
            if (insertion.kind() == Kind.ARM) {
                legs.addAll(assemble(insertion.path(), insertion.inner(), HunterRouteKind.FORTH));
                continue;
            }
            legs.addAll(loopLegs(host, insertion, sideInsertions(queue, insertion), kind));
            at = insertion.last();
        }
        if (at < host.size() - 1 || legs.isEmpty()) plain(legs, host.subList(at, host.size()), kind);
        return legs;
    }

    private List<Insertion> sideInsertions(Deque<Insertion> queue, Insertion loop) {
        List<Insertion> onSide = new ArrayList<>();
        List<Insertion> crossing = new ArrayList<>();
        while (!queue.isEmpty() && queue.peek().first() <= loop.last()) {
            Insertion inside = queue.poll();
            if (inside.kind() == Kind.LOOP && inside.last() > loop.last()) {
                notes.add(String.format(Locale.ROOT, "LINE_LOOP_CROSSED from=%d to=%d flown as an arm", inside.first(), inside.last()));
                crossing.add(new Insertion(inside.first() - loop.first(), inside.first() - loop.first(), Kind.ARM, inside.path(), inside.inner()));
            } else onSide.add(shifted(inside, loop.first(), loop.last()));
        }
        onSide.addAll(crossing);
        return onSide;
    }

    private List<Leg> loopLegs(LongList host, Insertion loop, List<Insertion> onSide, HunterRouteKind kind) {
        LongList side = host.subList(loop.first(), loop.last() + 1);
        List<Leg> legs = new ArrayList<>();
        if (loop.last() == host.size() - 1) {
            legs.addAll(assemble(side, onSide, kind));
            Insertion flipped = flipped(loop);
            legs.addAll(assemble(flipped.path(), flipped.inner(), HunterRouteKind.LOOP));
            return legs;
        }
        legs.addAll(assemble(loop.path(), loop.inner(), HunterRouteKind.LOOP));
        if (!onSide.isEmpty()) legs.addAll(assemble(side, onSide, kind));
        return legs;
    }

    private void plain(List<Leg> legs, LongList path, HunterRouteKind kind) {
        if (path.size() >= 2 || legs.isEmpty()) legs.add(new Leg(kind, smooth(path), 0));
    }

    private static Insertion shifted(Insertion insertion, int from, int to) {
        return new Insertion(insertion.first() - from, Math.min(insertion.last(), to) - from, insertion.kind(), insertion.path(), insertion.inner());
    }

    private static Insertion flipped(Insertion insertion) {
        List<Insertion> inner = new ArrayList<>();
        int size = insertion.path().size();
        for (Insertion sub : insertion.inner()) inner.add(sub.kind() == Kind.ARM ? new Insertion(size - 1 - sub.first(), size - 1 - sub.last(), sub.kind(), sub.path(), sub.inner())
            : new Insertion(size - 1 - sub.last(), size - 1 - sub.first(), sub.kind(), SkeletonGraph.reversed(sub.path()), sub.inner()));
        return new Insertion(insertion.first(), insertion.last(), insertion.kind(), SkeletonGraph.reversed(insertion.path()), inner);
    }

    private long nearestSkeleton(long cell) {
        long best = 0;
        double nearest = Double.MAX_VALUE;
        for (long pixel : graph.ordered()) {
            double d = distanceBetween(pixel, cell);
            if (d < nearest) {
                nearest = d;
                best = pixel;
            }
        }
        return best;
    }

    private List<double[]> smooth(LongList path) {
        List<double[]> points = new ArrayList<>();
        for (long pixel : path) points.add(new double[] {HunterCell.x(pixel) + 0.5, HunterCell.z(pixel) + 0.5});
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
