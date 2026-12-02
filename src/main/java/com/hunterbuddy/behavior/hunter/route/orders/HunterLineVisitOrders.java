package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterLineZone;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisitRefusals;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisits;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;
import java.util.function.LongPredicate;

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
            refuse(order, cell, lineRun.detour().held() ? "line kept" : "no line in that dimension");
            return;
        }
        if (!add && lineRun.portalExams().botVisit(order.cell())) {
            refuse(order, cell, "automatic point");
            return;
        }
        LongPredicate zone = point -> HunterLineZone.contains(runtime.world().server(), lineRun.lineDimension(), point);
        List<HunterLineTrack> before = lineRun.plannedTracks();
        lineRun.retrack((tracks, track, index) -> add ? HunterLineVisits.add(tracks, track, index, order.cell(), player.viewDistance(), zone)
            : HunterLineVisits.remove(tracks, track, index, order.cell(), player.viewDistance()));
        boolean changed = before != lineRun.plannedTracks();
        if (!changed) {
            String why = add ? "outside the drawn zone or already a point" : "not a point of the line";
            refuse(order, cell, why);
        }
        else if (add) runtime.log("LINE_VISIT_ADDED cell=" + cell + " at=during order=" + lineRun.lineText());
        else runtime.log("LINE_VISIT_REMOVED cell=" + cell);
    }

    private void refuse(HunterMapOrders.Order order, String cell, String why) {
        runtime.log("LINE_VISIT_REFUSED cell=" + cell + " reason=" + why);
        HunterLineVisitRefusals.refuse(runtime.world().server(), order.cell(), why, System.currentTimeMillis());
    }
}
