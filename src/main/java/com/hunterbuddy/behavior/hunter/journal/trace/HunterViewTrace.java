package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import java.util.stream.Collectors;

public final class HunterViewTrace {
    private HunterViewTrace() {}

    public static String format(HunterMapView view, double steady, double approach, double followed) {
        String branches = view.branches().stream().map(branch -> degrees(branch.heading()) + "@" + offset(view, branch.cell())
            + "/" + branch.size() + (branch.towardHighway() ? "/hw" : "")).collect(Collectors.joining(" "));
        return "VIEW branch=" + view.branchId() + " cursor=" + Math.round(view.cursor()) + " trail=" + degrees(view.trailHeading()) + " steady="
            + degrees(steady) + " anchor=" + offset(view, view.anchor())
            + " branches=[" + branches + "] chosen=" + (view.chosen() == null ? "none" : degrees(view.chosen().heading()))
            + " cause=" + view.cause() + " depth=" + (view.depth() < 0 ? "-" : Integer.toString(view.depth()))
            + " target=" + offset(view, view.target()) + " targetCap=" + (view.lost() ? "-" : degrees(view.targetHeading()))
            + " straight=" + view.straight() + " hw=" + Math.round(view.highwayDistance())
            + " look=" + (view.around() ? "around" : "forward") + " strict=" + (view.strict() ? 1 : 0)
            + " approach=" + Math.round(approach) + " followed=" + Math.round(followed);
    }

    private static String offset(HunterMapView view, Long cell) {
        return cell == null ? "none" : (HunterCell.x(cell) - view.chunkX()) + "," + (HunterCell.z(cell) - view.chunkZ());
    }

    private static String degrees(double radians) {
        return Long.toString(Math.round(Math.toDegrees(Math.IEEEremainder(radians, 2 * Math.PI))));
    }
}
