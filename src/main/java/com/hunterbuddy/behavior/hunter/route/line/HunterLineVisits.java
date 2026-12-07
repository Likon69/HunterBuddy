package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

public final class HunterLineVisits {
    private static final int NOTHING_FLOWN = -1;

    @FunctionalInterface
    public interface Edit {
        List<HunterLineTrack> apply(List<HunterLineTrack> tracks, int track, int index);
    }

    private HunterLineVisits() {}

    public static List<Long> cells(List<HunterLineTrack> tracks) {
        List<Long> visits = new ArrayList<>();
        for (HunterLineTrack track : tracks) for (int at = 0; at < track.vertices().size(); at++) if (track.kinds().get(at) == HunterRouteKind.VISIT) visits.add(track.vertices().get(at));
        return visits;
    }

    static List<HunterLineTrack> launched(HunterLineOrigin origin, List<HunterLineTrack> tracks, double toArrival, double toLine, HunterDimension selected,
                                          HunterPlayerView player, HunterRouteRuntime runtime, String text, LongPredicate zone) {
        if (origin != HunterLineOrigin.SELECTION) return List.copyOf(tracks);
        List<HunterLineTrack> ordered = HunterLineOrder.of(tracks, player.x() / 16 * toArrival, player.z() / 16 * toArrival);
        return launch(ordered, HunterLineVisitStore.take(runtime.world().server(), selected), toLine, player.viewDistance(), runtime::log, text, zone);
    }

    static int advance(List<HunterLineTrack> tracks, int track, int index, Consumer<String> log) {
        noteReached(tracks, track, index, log);
        return index + 1;
    }

    static List<HunterLineTrack> launch(List<HunterLineTrack> tracks, List<Long> placed, double factor, int view, Consumer<String> log, String order, LongPredicate zone) {
        List<HunterLineTrack> result = tracks;
        for (long cell : placed) {
            long projected = projected(cell, factor);
            List<HunterLineTrack> next = add(result, 0, NOTHING_FLOWN, projected, view, zone);
            log.accept(next == result ? "LINE_VISIT_REFUSED cell=" + HunterCell.x(projected) + "," + HunterCell.z(projected) + " reason=outside the drawn zone of the line"
                : "LINE_VISIT_ADDED cell=" + HunterCell.x(projected) + "," + HunterCell.z(projected) + " at=before order=" + order);
            result = next;
        }
        return result;
    }

    static Set<Long> ahead(List<HunterLineTrack> tracks, int track, int vertex) {
        Set<Long> visits = new LinkedHashSet<>();
        for (int at = Math.max(0, track); at < tracks.size(); at++) {
            HunterLineTrack candidate = tracks.get(at);
            for (int index = at == track ? Math.max(0, vertex) : 0; index < candidate.vertices().size(); index++) {
                if (candidate.kinds().get(index) == HunterRouteKind.VISIT) visits.add(candidate.vertices().get(index));
            }
        }
        return visits;
    }

    public static Set<Long> inOtherDimension(List<Long> visits, double factor) {
        Set<Long> back = new LinkedHashSet<>();
        for (long cell : visits) back.add(original(cell, factor));
        return back;
    }

    public static long original(long cell, double factor) {
        return HunterCell.key((int) Math.floor(HunterCell.x(cell) / factor), (int) Math.floor(HunterCell.z(cell) / factor));
    }

    public static long projected(long cell, double factor) {
        return HunterCell.key((int) Math.floor((HunterCell.x(cell) + 0.5) * factor), (int) Math.floor((HunterCell.z(cell) + 0.5) * factor));
    }

    public enum Placement { OUTSIDE, BEHIND, AHEAD }

    public static Placement placement(List<HunterLineTrack> tracks, int current, int index, long cell, LongPredicate zone) {
        int owner = ownerOf(tracks, cell, zone);
        if (owner < 0) return Placement.OUTSIDE;
        HunterPolyline.Projection near = HunterPolyline.project(tracks.get(owner).vertices(), HunterPolyline.point(cell));
        return owner < current || owner == current && near.cursor() < index ? Placement.BEHIND : Placement.AHEAD;
    }

    public static List<HunterLineTrack> add(List<HunterLineTrack> tracks, int current, int index, long cell, int view, LongPredicate zone) {
        int owner = ownerOf(tracks, cell, zone);
        if (owner < 0 || contains(tracks, cell)) return tracks;
        HunterLineTrack track = tracks.get(owner);
        HunterPolyline.Projection near = HunterPolyline.project(track.vertices(), HunterPolyline.point(cell));
        boolean passed = owner < current || owner == current && near.cursor() < index;
        int target = passed ? current : owner;
        HunterLineTrack edited = tracks.get(target);
        List<Long> vertices = new ArrayList<>(edited.vertices());
        List<HunterRouteKind> kinds = new ArrayList<>(edited.kinds());
        if (passed) {
            vertices.add(index + 1, cell);
            kinds.add(index + 1, HunterRouteKind.VISIT);
        } else {
            HunterVisitDetour.Plan plan = HunterVisitDetour.of(vertices, kinds, cell, view, owner == current ? index : 0);
            if (plan.triangle()) {
                for (int at = plan.entryAt(); at < plan.exitAt(); at++) kinds.set(at, HunterRouteKind.BYPASSED);
                vertices.add(plan.exitAt(), plan.exit());
                kinds.add(plan.exitAt(), HunterRouteKind.VISIT_RETURN);
                vertices.add(plan.exitAt(), cell);
                kinds.add(plan.exitAt(), HunterRouteKind.VISIT);
                vertices.add(plan.entryAt(), plan.entry());
                kinds.add(plan.entryAt(), HunterRouteKind.VISIT_ENTRY);
            } else {
                vertices.add(plan.visitAt(), cell);
                kinds.add(plan.visitAt(), HunterRouteKind.VISIT);
            }
        }
        return replaced(tracks, target, edited, vertices, kinds, view, addedAround(edited, cell, view, zone));
    }

    public static List<HunterLineTrack> remove(List<HunterLineTrack> tracks, int current, int index, long cell, int view) {
        for (int owner = 0; owner < tracks.size(); owner++) {
            HunterLineTrack track = tracks.get(owner);
            for (int at = 0; at < track.vertices().size(); at++) {
                if (track.kinds().get(at) != HunterRouteKind.VISIT || track.vertices().get(at) != cell) continue;
                boolean here = owner == current;
                boolean flown = owner < current || here && at < index;
                boolean pointAimed = here && at == index;
                List<Long> vertices = new ArrayList<>(track.vertices());
                List<HunterRouteKind> kinds = new ArrayList<>(track.kinds());
                if (pointAimed || !flown) drop(vertices, kinds, at, here ? index : 0);
                else release(kinds, at);
                return replaced(tracks, owner, track, vertices, kinds, view, withoutVisit(track, vertices, kinds, cell, view));
            }
        }
        return tracks;
    }

    private record Block(int start, int end, int entry, int exit) {}

    private static Block block(List<HunterRouteKind> kinds, int at) {
        int before = at - 1, after = at + 1;
        while (before >= 0 && kinds.get(before).point() && !kinds.get(before).bound()) before--;
        while (after < kinds.size() && kinds.get(after).point() && !kinds.get(after).bound()) after++;
        boolean bounded = before >= 0 && after < kinds.size();
        boolean closed = bounded && kinds.get(before) == HunterRouteKind.VISIT_ENTRY && kinds.get(after) == HunterRouteKind.VISIT_RETURN;
        return closed ? new Block(before + 1, after, before, after) : new Block(before + 1, after, -1, -1);
    }

    private static boolean alone(List<HunterRouteKind> kinds, Block block, int at) {
        if (block.exit() < 0) return false;
        for (int next = block.start(); next < block.end(); next++) if (next != at && kinds.get(next) == HunterRouteKind.VISIT) return false;
        return true;
    }

    private static void drop(List<Long> vertices, List<HunterRouteKind> kinds, int at, int floor) {
        Block block = block(kinds, at);
        if (!alone(kinds, block, at)) {
            vertices.remove(at);
            kinds.remove(at);
            return;
        }
        for (int next = block.start(); next < block.end(); next++) if (kinds.get(next) == HunterRouteKind.BYPASSED) kinds.set(next, HunterRouteKind.TRUNK);
        List<Integer> gone = new ArrayList<>(List.of(at));
        for (int end : new int[] {block.entry(), block.exit()}) {
            if (end >= floor) gone.add(end);
            else kinds.set(end, HunterRouteKind.TRUNK);
        }
        gone.stream().sorted(Comparator.reverseOrder()).forEach(next -> {
            vertices.remove(next.intValue());
            kinds.remove(next.intValue());
        });
    }

    private static void release(List<HunterRouteKind> kinds, int at) {
        Block block = block(kinds, at);
        if (alone(kinds, block, at)) kinds.set(block.exit(), HunterRouteKind.TRUNK);
        kinds.set(at, HunterRouteKind.TRUNK);
    }

    public static void noteReached(List<HunterLineTrack> tracks, int track, int index, Consumer<String> log) {
        if (track < 0 || track >= tracks.size() || index < 0 || index >= tracks.get(track).vertices().size()) return;
        if (tracks.get(track).kinds().get(index) != HunterRouteKind.VISIT) return;
        long cell = tracks.get(track).vertices().get(index);
        log.accept("LINE_VISIT_REACHED cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell));
    }

    private static boolean contains(List<HunterLineTrack> tracks, long cell) { return cells(tracks).contains(cell); }

    private static int ownerOf(List<HunterLineTrack> tracks, long cell, LongPredicate zone) {
        for (int at = 0; at < tracks.size(); at++) if (tracks.get(at).cells().contains(cell)) return at;
        if (!zone.test(cell)) return -1;
        int nearest = -1;
        double best = Double.POSITIVE_INFINITY;
        for (int at = 0; at < tracks.size(); at++) {
            if (tracks.get(at).vertices().size() < 2) continue;
            double distance = HunterPolyline.project(tracks.get(at).vertices(), HunterPolyline.point(cell)).distance();
            if (distance < best) {
                best = distance;
                nearest = at;
            }
        }
        return nearest;
    }

    private record Footprint(List<Long> cells, List<Long> detour) {}

    private static boolean near(long visit, long cell, int view) {
        long dx = HunterCell.x(cell) - HunterCell.x(visit), dz = HunterCell.z(cell) - HunterCell.z(visit);
        return dx * dx + dz * dz <= (long) view * view;
    }

    private static Footprint addedAround(HunterLineTrack track, long visit, int view, LongPredicate zone) {
        LongSet known = new LongOpenHashSet(track.cells());
        List<Long> cells = new ArrayList<>(track.cells());
        List<Long> detour = new ArrayList<>(track.detour());
        for (int dx = -view; dx <= view; dx++) for (int dz = -view; dz <= view; dz++) {
            long cell = HunterCell.key(HunterCell.x(visit) + dx, HunterCell.z(visit) + dz);
            if (near(visit, cell, view) && zone.test(cell) && known.add(cell)) {
                cells.add(cell);
                detour.add(cell);
            }
        }
        return new Footprint(cells, detour);
    }

    private static Footprint withoutVisit(HunterLineTrack track, List<Long> vertices, List<HunterRouteKind> kinds, long removed, int view) {
        List<Long> stillVisited = new ArrayList<>();
        for (int at = 0; at < vertices.size(); at++) if (kinds.get(at) == HunterRouteKind.VISIT) stillVisited.add(vertices.get(at));
        LongSet gone = new LongOpenHashSet();
        for (long cell : track.detour()) if (near(removed, cell, view) && stillVisited.stream().noneMatch(visit -> near(visit, cell, view))) gone.add(cell);
        if (gone.isEmpty()) return new Footprint(track.cells(), track.detour());
        return new Footprint(track.cells().stream().filter(cell -> !gone.contains(cell.longValue())).toList(),
            track.detour().stream().filter(cell -> !gone.contains(cell.longValue())).toList());
    }

    private static List<HunterLineTrack> replaced(List<HunterLineTrack> tracks, int at, HunterLineTrack old, List<Long> vertices, List<HunterRouteKind> kinds, int view,
                                                  Footprint footprint) {
        List<HunterLineTrack> result = new ArrayList<>(tracks);
        result.set(at, new HunterLineTrack(old.id(), footprint.cells(), vertices, HunterLineTracks.reach(vertices, footprint.cells(), view), kinds, footprint.detour()));
        return List.copyOf(result);
    }
}
