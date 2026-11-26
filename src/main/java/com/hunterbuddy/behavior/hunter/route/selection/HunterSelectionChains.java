package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

public final class HunterSelectionChains {
    public record Input(HunterSelectionPlan plan, Map<String, HunterTrailMap.Branch> branches, Collection<HunterTrailMap.Junction> junctions, LongPredicate trail, double closing) {}

    public record Chain(List<String> ids, List<Long> cells, Set<Long> band, double width) {
        public Chain { ids = List.copyOf(ids); cells = List.copyOf(cells); band = Set.copyOf(band); }

        public String id() { return ids.getFirst(); }
    }

    private record Piece(String id, List<Long> cells, double width, Set<Long> band) {}

    private record End(int piece, boolean tail) {}

    private record Joined(List<Piece> pieces, Map<End, End> links, LongPredicate trail, Consumer<String> log) {}

    private HunterSelectionChains() {}

    public static LongPredicate gridTrail(HunterGrid grid) {
        return cell -> {
            HunterCell known = grid.cell(HunterCell.x(cell), HunterCell.z(cell));
            return known != null && known.era().trail();
        };
    }

    public record Axis(String id, List<Long> cells, double width) {}

    public static Chain single(Axis axis, LongPredicate trail, double closing) {
        return new Chain(List.of(axis.id()), axis.cells(), HunterSelectionCorridor.band(axis.cells(), axis.width(), trail, closing), axis.width());
    }

    public static List<Chain> of(Input input, Consumer<String> log) {
        List<Piece> retained = retained(pieces(input), log);
        Joined joined = new Joined(retained, joins(retained, input.junctions()), input.trail(), log);
        List<Chain> chains = new ArrayList<>();
        Set<Integer> used = new HashSet<>();
        for (int index = 0; index < retained.size(); index++) {
            if (used.contains(index)) continue;
            if (!joined.links().containsKey(new End(index, false))) chains.add(chain(joined, new End(index, false), used));
            else if (!joined.links().containsKey(new End(index, true))) chains.add(chain(joined, new End(index, true), used));
        }
        for (int index = 0; index < retained.size(); index++) if (!used.contains(index)) chains.add(chain(joined, new End(index, false), used));
        return List.copyOf(chains);
    }

    private static List<Piece> pieces(Input input) {
        List<Piece> pieces = new ArrayList<>();
        for (HunterSelectionPlan.Step step : input.plan().steps()) {
            HunterTrailMap.Branch branch = input.branches().get(step.id());
            if (step.start() == null || branch == null) continue;
            List<Long> line = step.reverse() ? branch.line().reversed() : branch.line();
            int first = line.indexOf(step.start()), last = line.indexOf(step.end());
            if (first < 0 || last <= first) continue;
            List<Long> cells = line.subList(first, last + 1);
            pieces.add(new Piece(step.id(), cells, branch.width(), HunterSelectionCorridor.band(cells, branch.width(), input.trail(), input.closing())));
        }
        return pieces;
    }

    private static List<Piece> retained(List<Piece> pieces, Consumer<String> log) {
        List<Piece> longestFirst = new ArrayList<>(pieces);
        longestFirst.sort(Comparator.comparingInt((Piece piece) -> -piece.band().size()));
        HunterSelectionTwins kept = new HunterSelectionTwins();
        Set<Piece> retained = new HashSet<>();
        for (Piece piece : longestFirst) {
            if (kept.covers(piece.cells())) {
                log.accept("LINE_CHAIN_SEEN id=" + piece.id() + " the whole axis lies within the half width of a retained piece");
                continue;
            }
            kept.keep(piece.cells(), piece.width());
            retained.add(piece);
        }
        return pieces.stream().filter(retained::contains).toList();
    }

    private static Map<End, End> joins(List<Piece> pieces, Collection<HunterTrailMap.Junction> junctions) {
        Map<String, Integer> byId = new HashMap<>();
        for (int index = 0; index < pieces.size(); index++) byId.put(pieces.get(index).id(), index);
        Map<End, End> joined = new HashMap<>();
        for (HunterTrailMap.Junction junction : junctions) {
            List<End> ends = new ArrayList<>();
            for (HunterTrailMap.Port port : junction.ports()) {
                Integer index = byId.get(port.branch());
                End end = index == null ? null : endAt(pieces.get(index), index, port.cell());
                if (end != null) ends.add(end);
            }
            for (int a = 0; a < ends.size(); a++) for (int b = a + 1; b < ends.size(); b++) {
                End first = ends.get(a), second = ends.get(b);
                if (first.piece() == second.piece() || joined.containsKey(first) || joined.containsKey(second)) continue;
                joined.put(first, second);
                joined.put(second, first);
            }
        }
        return joined;
    }

    private static End endAt(Piece piece, int index, long cell) {
        double head = distance(piece.cells().getFirst(), cell), tail = distance(piece.cells().getLast(), cell);
        if (Math.min(head, tail) > HunterSelectionCorridor.reach(piece.width())) return null;
        return new End(index, tail < head);
    }

    private static double distance(long a, long b) { return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b)); }

    private static Chain chain(Joined joined, End start, Set<Integer> used) {
        End enter = start;
        List<String> ids = new ArrayList<>();
        List<Long> cells = new ArrayList<>();
        Set<Long> band = new LinkedHashSet<>();
        double width = 0;
        while (enter != null && used.add(enter.piece())) {
            Piece piece = joined.pieces().get(enter.piece());
            ids.add(piece.id());
            cells.addAll(enter.tail() ? piece.cells().reversed() : piece.cells());
            band.addAll(piece.band());
            width = Math.max(width, piece.width());
            End next = joined.links().get(new End(enter.piece(), !enter.tail()));
            if (next != null) joined.log().accept("LINE_CHAIN_JUNCTION from=" + piece.id() + " to=" + joined.pieces().get(next.piece()).id());
            enter = next;
        }
        return new Chain(ids, cells, band, width);
    }
}
