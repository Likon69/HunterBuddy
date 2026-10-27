package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongPredicate;

final class HunterCourse {
    static final int NONE = -1;
    private static final int KEPT_BEHIND_CELLS = 32;
    private static final int PROJECTION_WINDOW_CELLS = 4;
    private final List<Long> cells = new ArrayList<>();
    private final Set<Long> members = new HashSet<>();
    private int index;
    private int farthestGoal;
    private String branch;
    private boolean endOpen;
    private boolean continuing;

    boolean empty() { return cells.isEmpty(); }
    boolean belongsTo(String id) { return Objects.equals(branch, id); }
    boolean contains(long cell) { return members.contains(cell); }
    long end() { return cells.getLast(); }
    int size() { return cells.size(); }
    int index() { return index; }
    boolean continuing() { return continuing; }
    List<Long> ahead(int last) { return List.copyOf(cells.subList(index, last + 1)); }

    void seed(String id, long cell) {
        clear();
        cells.add(cell);
        members.add(cell);
        branch = id;
        endOpen = true;
    }

    void clear() {
        cells.clear();
        members.clear();
        index = 0;
        farthestGoal = 0;
        continuing = false;
    }

    void extend(List<Long> chain, boolean open) {
        cells.addAll(chain);
        members.addAll(chain);
        endOpen = open;
    }

    void judge() { continuing = cellsAhead() || endOpen; }
    boolean passed(long playerCell, HunterGroundPoint player) {
        if (cellsAhead()) return false;
        if (cells.size() == 1) return playerCell != cells.getFirst();
        return HunterPolyline.project(cells.subList(cells.size() - 2, cells.size()), player).cursor() >= 1;
    }

    private boolean cellsAhead() { return index < cells.size() - 1; }

    void advance(HunterGroundPoint player) {
        int last = Math.min(cells.size() - 1, index + PROJECTION_WINDOW_CELLS);
        if (last > index) index += (int) HunterPolyline.project(cells.subList(index, last + 1), player).cursor();
        trim();
    }

    int goal(HunterGroundPoint player, double risk, LongPredicate ahead) {
        int first = Math.max(index + 1, farthestGoal);
        for (int i = cells.size() - 1; i >= first; i--) {
            long cell = cells.get(i);
            if (ahead.test(cell) && HunterPolyline.point(cell).distanceTo(player) > risk) return farthestGoal = i;
        }
        return NONE;
    }

    boolean near(HunterGroundPoint player, double reach) {
        for (int i = index; i < cells.size(); i++) if (HunterPolyline.point(cells.get(i)).distanceTo(player) <= reach) return true;
        return false;
    }

    boolean beside(long cell, double reach) {
        if (cells.size() < 2) return false;
        HunterPolyline.Projection projection = HunterPolyline.project(cells, HunterPolyline.point(cell));
        return projection.cursor() < cells.size() - 1 && projection.distance() <= reach;
    }

    private void trim() {
        int drop = index - KEPT_BEHIND_CELLS;
        if (drop <= 0) return;
        List<Long> dropped = cells.subList(0, drop);
        dropped.forEach(members::remove);
        dropped.clear();
        index -= drop;
        farthestGoal = Math.max(0, farthestGoal - drop);
    }
}
