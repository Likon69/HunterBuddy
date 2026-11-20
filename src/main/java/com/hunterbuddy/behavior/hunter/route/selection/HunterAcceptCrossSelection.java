package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;

final class HunterAcceptCrossSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterAcceptCrossSelection(HunterRoute route, HunterSelectionRequest request) { super("accept-cross-and-follow-selection-order"); this.route = route; this.request = request; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            String server = route.runtime().world().server();
            if (HunterMapOrders.peekSelection(server) != request.order()) return fail(FailureCode.REFUSED, "selection replaced before activation");
            HunterMapOrders.takeSelection(server);
            String refusal = route.lineRun().lineActive() ? "busy: flying the crossing line" : null;
            List<HunterLineTrack> tracks = refusal != null ? List.of()
                : HunterLineTracks.of(request.plan(), request.branches(), route.session().dimension(), route.settings().decimal("air-arrival-blocks") / 16);
            if (refusal == null && tracks.isEmpty()) refusal = "no selected branch has a path";
            if (refusal == null) {
                HunterTrailMap.Branch first = request.branches().get(tracks.getFirst().id());
                long cell = request.plan().steps().stream().filter(step -> step.start() != null && step.id().equals(first.id())).findFirst().orElseThrow().start();
                String text = "selection: " + tracks.size() + " tracks, " + Math.round(HunterLineTracks.chunks(tracks) * 16) + " blocks";
                refusal = route.pilot().crossSelectionOrder(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(first.id()),
                    route.session().dimension(), cell), tracks, text);
                if (refusal == null) route.selection().cancel("replaced");
                if (refusal == null) route.runtime().log("SELECTION_CROSS tracks=" + tracks.size() + " ids="
                    + tracks.stream().map(HunterLineTrack::id).toList() + " cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell));
            }
            if (refusal != null) {
                route.runtime().log("SELECTION_CROSS_REFUSED reason=" + refusal);
                HunterMapOrders.go(server, "cross and follow selection: refused: " + refusal, false);
            }
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
