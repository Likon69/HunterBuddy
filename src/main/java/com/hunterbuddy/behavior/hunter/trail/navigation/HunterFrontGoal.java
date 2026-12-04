package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.LongPredicate;

public final class HunterFrontGoal {
    interface Aim {
        double blocks(long cell);
        boolean inWindow(long cell);
        boolean trail(long cell);
    }

    private Long previousCenter;

    public void reset() { previousCenter = null; }

    static final String FRONT = "front";
    static final String DEAD_END = "dead-end";

    public record Goal(long cell, int index, String reason, HunterFrontSection.Target centered, boolean admitted) {
        public Goal(long cell, int index, String reason, HunterFrontSection.Target centered) { this(cell, index, reason, centered, false); }

        boolean onBranch() { return reason.equals(FRONT) || reason.equals(DEAD_END); }
        public long target() { return centered == null ? cell : centered.cell(); }

        public String sectionLog() {
            return centered == null ? " cut=0 cutDx=unknown cutDz=unknown"
                : String.format(Locale.ROOT, " cut=%d cutDx=%.3f cutDz=%.3f", centered.size(), centered.dx(), centered.dz());
        }
    }

    public Goal choose(HunterFrontPath.Found found, Aim aim, LongPredicate unavailable) { return choose(found, aim, unavailable, cell -> false); }

    public Goal choose(HunterFrontPath.Found found, Aim aim, LongPredicate unavailable, LongPredicate frontier) {
        Goal selected = selected(found, aim, unavailable, frontier);
        if (selected == null || found.sections() == null) { reset(); return selected; }
        HunterFrontSection.Target centered = found.sections().center(selected.cell(), found.path().get(selected.index()),
            cell -> usable(cell, aim, unavailable), previousCenter);
        if (centered == null) { reset(); return selected; }
        previousCenter = centered.cell();
        return new Goal(selected.cell(), selected.index(), selected.reason(), centered, selected.admitted());
    }

    private Goal selected(HunterFrontPath.Found found, Aim aim, LongPredicate unavailable, LongPredicate frontier) {
        List<Long> path = found.path();
        boolean corridor = found.outcome() == HunterFrontPath.Outcome.RETURN;
        for (int at = path.size() - 1; at >= 0; at--) {
            Optional<Long> cell = corridor && open(path.get(at), aim, unavailable) ? Optional.of(path.get(at)) : target(path.get(at), aim, unavailable);
            if (cell.isPresent()) return new Goal(cell.get(), at, reason(found), null);
            if (at == path.size() - 1 && found.outcome() == HunterFrontPath.Outcome.FRONT && admitted(path.get(at), aim, unavailable, frontier)) {
                return new Goal(path.get(at), at, reason(found), null, true);
            }
        }
        return null;
    }

    private static boolean admitted(long cell, Aim aim, LongPredicate unavailable, LongPredicate frontier) {
        return aim.trail(cell) && aim.inWindow(cell) && !unavailable.test(cell) && frontier.test(cell);
    }

    public boolean reachable(HunterFrontPath.Found found, Aim aim, LongPredicate unavailable) {
        return selected(found, aim, unavailable, cell -> false) != null;
    }

    private static String reason(HunterFrontPath.Found found) {
        return switch (found.outcome()) {
            case FRONT -> FRONT;
            case DEAD_END -> DEAD_END;
            case RETURN -> "return";
            default -> "beyond-reach";
        };
    }

    private static Optional<Long> target(long cell, Aim aim, LongPredicate unavailable) {
        if (aim.trail(cell)) return Optional.of(cell).filter(own -> usable(own, aim, unavailable));
        return beside(cell, aim, unavailable).stream().min(Long::compare);
    }

    private static List<Long> beside(long cell, Aim aim, LongPredicate unavailable) {
        List<Long> cells = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long next = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
            if (usable(next, aim, unavailable)) cells.add(next);
        }
        return cells;
    }

    private static boolean usable(long cell, Aim aim, LongPredicate unavailable) {
        return aim.trail(cell) && open(cell, aim, unavailable);
    }

    private static boolean open(long cell, Aim aim, LongPredicate unavailable) {
        return aim.inWindow(cell) && aim.blocks(cell) > BaritoneElytraTo.ARRIVAL_RANGE && !unavailable.test(cell);
    }

    public String refusals(HunterFrontPath.Found found, Aim aim, LongPredicate unavailable) {
        List<Long> path = found.path();
        long window = path.stream().filter(cell -> !aim.inWindow(cell)).count();
        long near = path.stream().filter(cell -> aim.blocks(cell) <= BaritoneElytraTo.ARRIVAL_RANGE).count();
        long off = path.stream().filter(cell -> !aim.trail(cell)).count();
        long bare = path.stream().filter(cell -> !aim.trail(cell) && beside(cell, aim, unavailable).isEmpty()).count();
        return "window=" + window + " near=" + near + " offTrail=" + off + " noBeside=" + bare + " unavailable=" + path.stream().filter(unavailable::test).count();
    }
}
