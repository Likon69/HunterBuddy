package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontGoal;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import java.util.Objects;
import java.util.function.Consumer;

public final class HunterFrontChosen {
    private Long previous;

    public void note(Consumer<String> log, HunterFrontGoal.Goal goal, HunterFrontPath.Found plan, int distanceChunks) {
        Long target = goal == null ? null : goal.target();
        if (Objects.equals(previous, target)) return;
        log.accept("FRONT_CHOSEN target=" + text(target) + " cell=" + (goal == null ? "none" : text(goal.cell())) + " prev=" + text(previous)
            + " reason=" + (goal == null ? "none" : goal.reason()) + " outcome=" + plan.outcome()
            + " index=" + (goal == null ? "none" : goal.index() + "/" + plan.path().size()) + " others=" + plan.others().size()
            + " distChunks=" + (goal == null ? "none" : String.valueOf(distanceChunks)));
        previous = target;
    }

    private static String text(Long cell) { return cell == null ? "none" : HunterCell.x(cell) + "," + HunterCell.z(cell); }
}
