package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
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

    static List<HunterLineTrack> launched(HunterLineOrigin origin, List<HunterLineTrack> tracks, double toArrival, HunterPlayerView player, HunterRouteRuntime runtime,
                                          HunterRouteSession session, String text, LongPredicate zone) {
        if (origin != HunterLineOrigin.SELECTION) return List.copyOf(tracks);
        List<HunterLineTrack> ordered = HunterLineOrder.of(tracks, player.x() / 16 * toArrival, player.z() / 16 * toArrival);
        return launch(ordered, HunterLineVisitStore.take(runtime.world().server(), session.dimension()), toArrival, player.viewDistance(), runtime::log, text, zone);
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
            int segment = (int) Math.floor(near.cursor());
            int position = Math.min(segment + 1, vertices.size());
            while (position < kinds.size() && isVisit(kinds.get(position))) position++;
            vertices.add(position, cell);
            kinds.add(position, HunterRouteKind.VISIT);
            vertices.add(position + 1, foot(track.vertices(), near.cursor()));
            kinds.add(position + 1, HunterRouteKind.VISIT_RETURN);
        }
        return replaced(tracks, target, edited, vertices, kinds, view, addedAround(edited, cell, view, zone));
    }

    public static List<HunterLineTrack> remove(List<HunterLineTrack> tracks, int current, int index, long cell, int view) {
        for (int owner = 0; owner < tracks.size(); owner++) {
            HunterLineTrack track = tracks.get(owner);
            for (int at = 0; at < track.vertices().size(); at++) {
                if (track.kinds().get(at) != HunterRouteKind.VISIT || track.vertices().get(at) != cell) continue;
                boolean hasReturn = at + 1 < track.kinds().size() && track.kinds().get(at + 1) == HunterRouteKind.VISIT_RETURN;
                boolean here = owner == current;
                boolean flown = owner < current || here && at < index;
                boolean pointAimed = here && at == index;
                boolean returnAimed = here && hasReturn && at + 1 == index;
                boolean dropPoint = pointAimed || !flown;
                boolean dropReturn = hasReturn && (pointAimed || returnAimed || !flown);
                List<Long> vertices = new ArrayList<>(track.vertices());
                List<HunterRouteKind> kinds = new ArrayList<>(track.kinds());
                if (hasReturn && !dropReturn) kinds.set(at + 1, HunterRouteKind.TRUNK);
                if (dropReturn) { vertices.remove(at + 1); kinds.remove(at + 1); }
                if (dropPoint) { vertices.remove(at); kinds.remove(at); }
                else kinds.set(at, HunterRouteKind.TRUNK);
                return replaced(tracks, owner, track, vertices, kinds, view, withoutVisit(track, vertices, kinds, cell, view));
            }
        }
        return tracks;
    }

    public static void noteReached(List<HunterLineTrack> tracks, int track, int index, Consumer<String> log) {
        if (track < 0 || track >= tracks.size() || index < 0 || index >= tracks.get(track).vertices().size()) return;
        if (tracks.get(track).kinds().get(index) != HunterRouteKind.VISIT) return;
        long cell = tracks.get(track).vertices().get(index);
        log.accept("LINE_VISIT_REACHED cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell));
    }

    private static boolean isVisit(HunterRouteKind kind) { return kind == HunterRouteKind.VISIT || kind == HunterRouteKind.VISIT_RETURN; }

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

    private static long foot(List<Long> vertices, double cursor) {
        int segment = Math.min((int) Math.floor(cursor), vertices.size() - 2);
        if (segment < 0) return vertices.getFirst();
        double t = cursor - segment;
        long from = vertices.get(segment), to = vertices.get(segment + 1);
        return HunterCell.key((int) Math.round(HunterCell.x(from) + (HunterCell.x(to) - HunterCell.x(from)) * t),
            (int) Math.round(HunterCell.z(from) + (HunterCell.z(to) - HunterCell.z(from)) * t));
    }

    private static List<HunterLineTrack> replaced(List<HunterLineTrack> tracks, int at, HunterLineTrack old, List<Long> vertices, List<HunterRouteKind> kinds, int view,
                                                  Footprint footprint) {
        List<HunterLineTrack> result = new ArrayList<>(tracks);
        result.set(at, new HunterLineTrack(old.id(), footprint.cells(), vertices, HunterLineTracks.reach(vertices, footprint.cells(), view), kinds, footprint.detour()));
        return List.copyOf(result);
    }
}
