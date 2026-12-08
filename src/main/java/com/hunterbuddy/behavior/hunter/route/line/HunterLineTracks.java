package com.hunterbuddy.behavior.hunter.route.line;

import java.util.Comparator;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionChains;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionCorridor;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class HunterLineTracks {
    private static final double ERROR_CELLS = 1;
    private static final Set<HunterRouteKind> RETURNS = EnumSet.of(HunterRouteKind.BACK, HunterRouteKind.REFLOWN, HunterRouteKind.SHORTCUT);

    private HunterLineTracks() {}

    private static final double BLOCKS_PER_CHUNK = 16;

    public record Projection(double factor, double spacing, int view) {
        public double viewCells() { return view / factor; }
    }

    public static Projection projection(HunterDimension from, HunterSettings settings, int viewDistance) {
        return new Projection(from.project(1), settings.decimal("air-arrival-blocks") / BLOCKS_PER_CHUNK, viewDistance);
    }

    record Piece(String id, Set<Long> band, HunterBandSkeleton.Route route) {}

    public static List<HunterLineTrack> of(List<HunterSelectionChains.Chain> chains, Projection projection) { return of(chains, projection, ignored -> { }); }

    public static List<HunterLineTrack> of(List<HunterSelectionChains.Chain> chains, Projection projection, Consumer<String> log) { return build(chains, projection, log).tracks(); }

    public static List<HunterLineTrack> ordered(List<HunterSelectionChains.Chain> chains, Projection projection, Consumer<String> log) {
        Built built = build(chains, projection, log);
        HunterLinePlanReport.single(chains, built.routes(), built.tracks(), projection, log);
        return built.tracks();
    }

    private record Built(List<HunterLineTrack> tracks, List<HunterBandSkeleton.Route> routes) {}

    private static Built build(List<HunterSelectionChains.Chain> chains, Projection projection, Consumer<String> log) {
        LongSet claimed = new LongOpenHashSet();
        List<HunterLineTrack> tracks = new ArrayList<>();
        List<HunterBandSkeleton.Route> routes = new ArrayList<>();
        for (Piece piece : pieces(chains, projection)) {
            piece.route().notes().forEach(log);
            routes.add(piece.route());
            tracks.addAll(tracks(piece, projection, claimed));
        }
        return new Built(List.copyOf(tracks), List.copyOf(routes));
    }

    static List<Piece> pieces(List<HunterSelectionChains.Chain> chains, Projection projection) {
        Set<Long> union = new HashSet<>();
        for (HunterSelectionChains.Chain chain : chains) union.addAll(chain.band());
        List<Set<Long>> components = new HunterBandMask(union).components();
        components.sort(Comparator.comparingInt((Set<Long> component) -> chains.getFirst().cells().stream().anyMatch(component::contains) ? 0 : 1)
            .thenComparingInt(component -> -component.size()));
        List<Piece> pieces = new ArrayList<>();
        for (Set<Long> component : components) {
            HunterSelectionChains.Chain owner = chains.stream().filter(chain -> chain.cells().stream().anyMatch(component::contains)).findFirst().orElse(chains.getFirst());
            long hint = owner.cells().stream().filter(component::contains).findFirst().orElse(owner.cells().getFirst());
            pieces.add(new Piece(owner.id(), component, HunterBandSkeleton.of(new HunterBandMask(component), hint, projection.viewCells())));
        }
        return pieces;
    }

    private static List<HunterLineTrack> tracks(Piece piece, Projection projection, LongSet claimed) {
        List<Trimmed> sections = sections(piece, projection);
        List<Long> corridor = corridor(piece.band(), projection.factor(), claimed);
        List<List<Long>> shares = HunterCorridorShare.split(corridor, sections.stream().map(Trimmed::vertices).toList());
        List<HunterLineTrack> tracks = new ArrayList<>();
        for (int at = 0; at < sections.size(); at++) {
            Trimmed section = sections.get(at);
            tracks.add(new HunterLineTrack(piece.id(), shares.get(at), section.vertices(), reach(section.vertices(), shares.get(at), projection.view()), section.kinds()));
        }
        return tracks;
    }

    private static List<Trimmed> sections(Piece piece, Projection projection) {
        List<HunterBandSkeleton.Leg> legs = piece.route().legs().stream().filter(leg -> !RETURNS.contains(leg.kind())).toList();
        List<List<Long>> paths = new ArrayList<>();
        List<HunterRouteKind> kinds = new ArrayList<>();
        for (HunterBandSkeleton.Leg leg : legs) {
            List<Long> vertices = legVertices(leg, projection);
            if (vertices.isEmpty() || vertices.size() < 2 && piece.route().legs().size() > 1) continue;
            paths.add(vertices);
            kinds.add(leg.kind());
        }
        List<Trimmed> sections = new ArrayList<>();
        for (int at = 0; at < paths.size(); at++) {
            List<Long> vertices = paths.get(at);
            Trimmed section = new Trimmed(vertices, Collections.nCopies(vertices.size(), kinds.get(at)));
            if (freeEnd(paths, at, vertices.getLast())) section = stopWithinView(section, projection.view());
            if (freeEnd(paths, at, vertices.getFirst())) section = stopWithinView(section.reversed(), projection.view()).reversed();
            sections.add(section);
        }
        return sections;
    }

    private static boolean freeEnd(List<List<Long>> paths, int own, long end) {
        for (int at = 0; at < paths.size(); at++) {
            if (at != own && (paths.get(at).getFirst() == end || paths.get(at).getLast() == end)) return false;
        }
        return true;
    }

    private static List<Long> legVertices(HunterBandSkeleton.Leg leg, Projection projection) {
        List<Long> vertices = HunterPolyline.simplify(projected(leg.points(), projection.factor()), ERROR_CELLS);
        if (projection.factor() < 1 && !vertices.isEmpty()) vertices = spaced(vertices, projection.spacing());
        return resampled(vertices, Math.max(projection.factor(), projection.spacing()));
    }

    private record Trimmed(List<Long> vertices, List<HunterRouteKind> kinds) {
        Trimmed reversed() { return new Trimmed(vertices.reversed(), HunterRouteKind.reversedPath(kinds)); }
    }

    public static double plannedPercent(List<HunterLineTrack> tracks) {
        long total = tracks.stream().mapToLong(track -> track.cells().size()).sum();
        return total == 0 ? 100 : 100.0 * tracks.stream().mapToLong(track -> track.reachable().size()).sum() / total;
    }

    private static List<Long> projected(List<double[]> middle, double factor) {
        List<Long> points = new ArrayList<>();
        for (double[] point : middle) {
            long next = HunterCell.key((int) Math.floor(point[0] * factor), (int) Math.floor(point[1] * factor));
            if (points.isEmpty() || points.getLast().longValue() != next) points.add(next);
        }
        return points;
    }

    private static Trimmed stopWithinView(Trimmed path, int view) {
        List<Long> vertices = path.vertices();
        if (vertices.size() < 2) return path;
        long end = vertices.getLast();
        int outside = vertices.size() - 1;
        while (outside >= 0 && HunterPolyline.distance(vertices.get(outside), end) < view) outside--;
        if (outside < 0) return path;
        long from = vertices.get(outside), to = vertices.get(outside + 1);
        double low = 0, high = 1;
        for (int step = 0; step < 20; step++) {
            double middle = (low + high) / 2;
            if (distanceToEnd(from, to, middle, end) >= view) low = middle; else high = middle;
        }
        List<Long> kept = new ArrayList<>(vertices.subList(0, outside + 1));
        List<HunterRouteKind> kinds = new ArrayList<>(path.kinds().subList(0, outside + 1));
        long stop = lerp(from, to, low);
        if (stop != from) {
            kept.add(stop);
            kinds.add(path.kinds().get(outside + 1));
        }
        return new Trimmed(kept, kinds);
    }

    private static long lerp(long from, long to, double t) {
        return HunterCell.key((int) Math.round(HunterCell.x(from) + (HunterCell.x(to) - HunterCell.x(from)) * t),
            (int) Math.round(HunterCell.z(from) + (HunterCell.z(to) - HunterCell.z(from)) * t));
    }

    private static double distanceToEnd(long from, long to, double t, long end) { return HunterPolyline.distance(lerp(from, to, t), end); }

    static List<Long> reach(List<Long> vertices, List<Long> corridor, int view) {
        LongSet target = new LongOpenHashSet(corridor);
        LongList reached = new LongArrayList();
        LongSet marked = new LongOpenHashSet();
        for (int at = 0; at < vertices.size(); at++) {
            long from = vertices.get(Math.max(0, at - 1)), to = vertices.get(at);
            int samples = Math.max(1, (int) Math.ceil(HunterPolyline.distance(from, to)));
            for (int sample = at == 0 ? 0 : 1; sample <= samples; sample++) {
                int cx = (int) Math.round(HunterCell.x(from) + (HunterCell.x(to) - HunterCell.x(from)) * (double) sample / samples);
                int cz = (int) Math.round(HunterCell.z(from) + (HunterCell.z(to) - HunterCell.z(from)) * (double) sample / samples);
                for (int dx = -view; dx <= view; dx++) for (int dz = -view; dz <= view; dz++) {
                    if (dx * dx + dz * dz > view * view) continue;
                    long cell = HunterCell.key(cx + dx, cz + dz);
                    if (target.contains(cell) && marked.add(cell)) reached.add(cell);
                }
            }
        }
        return reached;
    }

    static List<Long> corridor(Set<Long> band, double factor, LongSet claimed) {
        LongList cells = new LongArrayList();
        for (long cell : band) {
            int minX = (int) Math.floor(HunterCell.x(cell) * factor), maxX = (int) Math.ceil((HunterCell.x(cell) + 1) * factor) - 1;
            int minZ = (int) Math.floor(HunterCell.z(cell) * factor), maxZ = (int) Math.ceil((HunterCell.z(cell) + 1) * factor) - 1;
            for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
                long next = HunterCell.key(x, z);
                if (claimed.add(next)) cells.add(next);
            }
        }
        return cells;
    }

    public static double heading(HunterLineTrack track) {
        List<Long> vertices = track.vertices();
        if (vertices.size() < 2) return 0;
        return Math.atan2(HunterCell.z(vertices.get(1)) - HunterCell.z(vertices.getFirst()), HunterCell.x(vertices.get(1)) - HunterCell.x(vertices.getFirst()));
    }

    public static double chunks(List<HunterLineTrack> tracks) {
        return tracks.stream().mapToDouble(track -> HunterPolyline.length(track.vertices())).sum();
    }

    private static List<Long> spaced(List<Long> vertices, double spacing) {
        List<Long> kept = new ArrayList<>();
        for (long cell : vertices) if (kept.isEmpty() || HunterPolyline.distance(cell, kept.getLast()) > spacing) kept.add(cell);
        if (!kept.getLast().equals(vertices.getLast())) kept.add(vertices.getLast());
        return kept;
    }

    private static List<Long> resampled(List<Long> vertices, double step) {
        List<Long> result = new ArrayList<>();
        for (long cell : vertices) {
            if (!result.isEmpty()) {
                long from = result.getLast();
                int parts = (int) Math.ceil(HunterPolyline.distance(from, cell) / step);
                for (int part = 1; part < parts; part++) {
                    double t = (double) part / parts;
                    long mid = HunterCell.key((int) Math.round(HunterCell.x(from) + (HunterCell.x(cell) - HunterCell.x(from)) * t),
                        (int) Math.round(HunterCell.z(from) + (HunterCell.z(cell) - HunterCell.z(from)) * t));
                    if (result.getLast().longValue() != mid) result.add(mid);
                }
            }
            if (result.isEmpty() || result.getLast().longValue() != cell) result.add(cell);
        }
        return result;
    }

    public static List<HunterLineTrack> drawn(List<HunterLineTrack> tracks, Map<Integer, Integer> skipped) {
        List<HunterLineTrack> drawn = new ArrayList<>();
        for (int track = 0; track < tracks.size(); track++) {
            HunterLineTrack planned = tracks.get(track);
            Integer cut = skipped.get(track);
            if (cut == null) drawn.add(planned);
            else if (cut > 0) drawn.add(new HunterLineTrack(planned.id(), planned.cells(), planned.vertices().subList(0, cut), planned.reachable(), planned.kinds().subList(0, cut), planned.detour()));
        }
        return drawn;
    }

    public static double arrivalHeading(List<Long> cells, int index, double fallback) {
        int to = Math.min(index, cells.size() - 1);
        int from = Math.max(0, to - 1);
        return to > from ? Math.atan2(HunterCell.z(cells.get(to)) - HunterCell.z(cells.get(from)), HunterCell.x(cells.get(to)) - HunterCell.x(cells.get(from))) : fallback;
    }
}
