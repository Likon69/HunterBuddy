package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisits;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;

final class HunterLineVisitOrders {
    private final HunterLineRun lineRun;
    private final HunterPlayerView player;
    private final HunterRouteRuntime runtime;

    HunterLineVisitOrders(HunterLineRun lineRun, HunterPlayerView player, HunterRouteRuntime runtime) {
        this.lineRun = lineRun;
        this.player = player;
        this.runtime = runtime;
    }

    void apply(HunterMapOrders.Order order) {
        String cell = HunterCell.x(order.cell()) + "," + HunterCell.z(order.cell());
        boolean add = order.kind() == HunterMapOrders.Kind.ADD_VISIT;
        if (!lineRun.lineToFly() || order.dimension() != lineRun.lineDimension()) {
            runtime.log("LINE_VISIT_REFUSED cell=" + cell + " reason=no line in that dimension");
            return;
        }
        List<HunterLineTrack> before = lineRun.plannedTracks();
        lineRun.retrack((tracks, track, index) -> add ? HunterLineVisits.add(tracks, track, index, order.cell(), player.viewDistance())
            : HunterLineVisits.remove(tracks, track, index, order.cell(), player.viewDistance()));
        boolean changed = before != lineRun.plannedTracks();
        if (!changed) runtime.log("LINE_VISIT_REFUSED cell=" + cell + " reason=" + (add ? "outside the corridor or already a point" : "not a point of the line"));
        else if (add) runtime.log("LINE_VISIT_ADDED cell=" + cell + " at=during order=" + lineRun.lineText());
        else runtime.log("LINE_VISIT_REMOVED cell=" + cell);
    }
}
