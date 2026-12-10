package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSurfaceExit;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;

final class HunterAcceptCrossSelection extends Action {
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterAcceptCrossSelection(HunterRoute route, HunterSelectionRequest request) { super("accept-cross-and-follow-selection-order"); this.route = route; this.request = request; }

    private void startHere(String server, HunterDimension selected, List<HunterLineTrack> tracks) {
        String text = "selection: " + tracks.size() + " tracks, " + Math.round(HunterLineTracks.chunks(tracks) * 16) + " blocks";
        route.lineRun().detour().yieldToOrder();
        route.crossingRun().crossingHold().noteLookOnly(false);
        route.pilot().cancelMapOrder();
        route.selection().cancel("replaced");
        route.lineRun().planSelectionHere(tracks, HunterLineTracks.heading(tracks.getFirst()), text, selected);
        route.runtime().log("SELECTION_CROSS_HERE tracks=" + tracks.size() + " ids=" + tracks.stream().map(HunterLineTrack::id).toList() + " selected=" + selected);
        route.branchControl().clearBranch();
        route.acquisition().deferAcquisition();
        HunterSurfaceExit.beginOrderedLine(route);
        HunterMapOrders.running(server, "cross and follow selection: flying the line here");
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            String server = route.runtime().world().server();
            if (HunterMapOrders.peekSelection(server) != request.order()) return fail(FailureCode.REFUSED, "selection replaced before activation");
            HunterMapOrders.takeSelection(server);
            String refusal = route.lineRun().lineActive() ? "busy: flying the crossing line" : null;
            HunterSelectionPlanner.Plan planned = request.computedPlan();
            if (refusal == null && planned == null) refusal = "the line was not computed";
            List<HunterLineTrack> tracks = planned == null ? List.of() : planned.tracks();
            if (refusal == null && request.order().dimension() != route.session().dimension()) {
                startHere(server, request.order().dimension(), tracks);
                return Success.INSTANCE;
            }
            if (refusal == null) {
                HunterMapOrders.Order cellOrder = request.cellOrder();
                String text = "selection: " + tracks.size() + " tracks, " + Math.round(HunterLineTracks.chunks(tracks) * 16) + " blocks";
                refusal = route.pilot().crossSelectionOrder(cellOrder, tracks, text, request.startTrail(route));
                if (refusal == null) route.selection().cancel("replaced");
                if (refusal == null) route.runtime().log("SELECTION_CROSS tracks=" + tracks.size() + " ids="
                    + tracks.stream().map(HunterLineTrack::id).toList() + " cell=" + HunterCell.x(cellOrder.cell()) + "," + HunterCell.z(cellOrder.cell()));
            }
            if (refusal != null) {
                HunterCrossRefusal.show(route, server, refusal);
            }
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
