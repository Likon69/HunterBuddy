package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import java.util.List;
import java.util.function.Consumer;

final class HunterSelectionGoal {
    static final double ARRIVAL = BaritoneElytraTo.ARRIVAL_RANGE / 16;
    static final double TOLERANCE = ARRIVAL;
    static final double PASS_MARGIN_BLOCKS = 16;
    static final double RENEW_MARGIN_BLOCKS = 48;
    static final int MAX_PASSES = 3;
    static final double END_LINE_BLOCKS = 2 * BaritoneElytraTo.ARRIVAL_RANGE;
    static final double PASS_RADIUS = ARRIVAL + PASS_MARGIN_BLOCKS / 16;
    static final double RENEW_RADIUS = ARRIVAL + RENEW_MARGIN_BLOCKS / 16;
    static final double END_AIR_BLOCKS = PASS_RADIUS * 16;

    record Goal(List<HunterGroundPoint> path, int cut) {}

    private HunterSelectionGoal() {}

    static Goal limit(List<HunterGroundPoint> path, int firstVertex, int held, boolean apexCut) {
        int last = path.size() - 1;
        if (apexCut) return new Goal(path, firstVertex + last);
        int heldIndex = held - firstVertex;
        if (held >= 0 && heldIndex >= 1 && heldIndex < last) return new Goal(List.copyOf(path.subList(0, heldIndex + 1)), held);
        int reach = withinChord(path);
        int chosen = reach;
        if (!far(path, chosen)) {
            chosen = -1;
            for (int index = reach + 1; index <= last; index++) if (far(path, index)) { chosen = index; break; }
            if (chosen < 0) chosen = last;
        }
        return new Goal(List.copyOf(path.subList(0, chosen + 1)), chosen < last ? firstVertex + chosen : -1);
    }

    static Goal next(HunterSelectionRun run, List<Long> line, HunterGroundPoint player, double distance, double width,
                     HunterSelectionPath.Flight flight, String id, Consumer<String> log) {
        HunterSelectionPath.Flight lead = run.goalStart() > flight.vertex() ? HunterSelectionPath.ahead(line, run.goalStart(), player, distance) : flight;
        int held = run.cutApex() < 0 ? -1 : run.cutApex() - lead.vertex();
        HunterSelectionApex.Cut apex = HunterSelectionApex.cut(lead.start(), lead.path(), width, ARRIVAL, held);
        if (apex.cut() && run.noteCut(lead.vertex() + apex.apex())) log.accept("SELECTION_TARGET_CUT branch=" + id + " apex=" + (lead.vertex() + apex.apex()));
        Goal goal = limit(apex.path(), lead.vertex(), run.goalCut(), apex.cut());
        for (int passes = 0; passes < MAX_PASSES && closeToTheCut(goal); passes++) {
            run.goalStart(goal.cut());
            lead = HunterSelectionPath.ahead(line, goal.cut(), player, distance);
            HunterSelectionApex.Cut again = HunterSelectionApex.cut(lead.start(), lead.path(), width, ARRIVAL, -1);
            goal = limit(again.path(), lead.vertex(), -1, again.cut());
        }
        run.goalCut(goal.cut());
        run.vertex(Math.max(flight.vertex(), run.goalStart()));
        return goal;
    }

    static boolean compact(List<Long> line, int vertex, HunterGroundPoint player, double remainingChunks) {
        if (remainingChunks * 16 <= END_LINE_BLOCKS) return false;
        for (int index = vertex; index < line.size(); index++) {
            if (HunterPolyline.point(line.get(index)).distanceTo(player) >= PASS_RADIUS) return false;
        }
        return true;
    }

    static boolean retraces(List<Long> line, int vertex) {
        List<Long> flown = line.subList(0, vertex);
        return line.subList(vertex, line.size()).stream()
            .allMatch(cell -> flown.stream().anyMatch(past -> HunterFrontPath.cellsApart(cell, past) <= ARRIVAL));
    }

    static boolean covered(HunterGrid grid, List<Long> line, int vertex) {
        if (grid == null) return false;
        for (long cell : line.subList(vertex, line.size())) {
            HunterCell known = grid.cell(HunterCell.x(cell), HunterCell.z(cell));
            if (!grid.wasReceived(cell) || known == null || known.era() == ChunkEra.UNSEEN) return false;
        }
        return true;
    }

    static boolean closeToTheCut(Goal goal) {
        return goal.cut() >= 0 && goal.path().getFirst().distanceTo(goal.path().getLast()) < RENEW_RADIUS;
    }

    private static boolean far(List<HunterGroundPoint> path, int index) {
        return path.getFirst().distanceTo(path.get(index)) >= RENEW_RADIUS;
    }

    private static int withinChord(List<HunterGroundPoint> path) {
        HunterGroundPoint player = path.getFirst();
        for (int end = 2; end < path.size(); end++) {
            for (int through = 1; through < end; through++) {
                if (distanceToSegment(path.get(through), player, path.get(end)) > TOLERANCE) return end - 1;
            }
        }
        return path.size() - 1;
    }

    private static double distanceToSegment(HunterGroundPoint point, HunterGroundPoint from, HunterGroundPoint to) {
        double dx = to.x() - from.x(), dz = to.z() - from.z();
        double length = dx * dx + dz * dz;
        double along = length == 0 ? 0 : Math.clamp(((point.x() - from.x()) * dx + (point.z() - from.z()) * dz) / length, 0, 1);
        return point.distanceTo(new HunterGroundPoint(from.x() + dx * along, from.z() + dz * along));
    }
}
