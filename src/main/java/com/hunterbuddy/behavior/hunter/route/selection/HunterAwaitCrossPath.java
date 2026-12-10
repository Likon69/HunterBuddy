package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.concurrent.CompletableFuture;
import java.util.LinkedHashMap;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterSelectionRegions;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownPaths;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;

final class HunterAwaitCrossPath extends Action {
    private static final int WAIT_LOG_TICKS = 100;
    private final HunterRoute route;
    private final HunterSelectionRequest request;

    HunterAwaitCrossPath(HunterRoute route, HunterSelectionRequest request) {
        super("await-cross-selection-path");
        this.route = route;
        this.request = request;
        limit(HunterPlanReadiness.BUDGET_TICKS + HunterKnownPaths.maxFieldTicks());
    }

    private static List<HunterTrailMap.Junction> mergedJunctions(HunterGrid grid, HunterSelectionRegions.Data fileData) {
        Map<String, HunterTrailMap.Junction> byId = new LinkedHashMap<>();
        fileData.junctions().forEach(junction -> byId.put(junction.id(), junction));
        grid.trailMap().junctions().forEach(junction -> byId.put(junction.id(), junction));
        return List.copyOf(byId.values());
    }

    private CompletableFuture<HunterSelectionRegions.Data> readTrail() {
        Map<String, HunterTrailMap.Branch> branches = Map.copyOf(request.branches());
        double closing = HunterLineTracks.projection(request.order().dimension(), route.settings(), route.player().viewDistance()).viewCells();
        return route.runtime().regions().selectionTrail(HunterSelectionBand.regionsAround(branches, closing), Set.copyOf(request.order().exits()), request.order().dimension());
    }

    private HunterSelectionPlanner.Job<HunterSelectionPlanner.Plan> startPlanning(HunterSelectionRegions.Data fileData) {
        HunterDimension selected = request.order().dimension();
        HunterGrid grid = route.runtime().regions().grid(selected);
        Map<String, HunterTrailMap.Branch> branches = Map.copyOf(request.branches());
        HunterLineTracks.Projection projection = HunterLineTracks.projection(selected, route.settings(), route.player().viewDistance());
        HunterSelectionPlanner.Selection selection = new HunterSelectionPlanner.Selection(selected, request.order().exits(), branches, mergedJunctions(grid, fileData));
        LongPredicate trail = grid.trailSnapshot(HunterSelectionBand.regionsAround(branches, projection.viewCells())).or(fileData.trail());
        request.notePlannerTrail(trail);
        HunterGroundPoint here = request.here(route);
        HunterSelectionChains.Input input = HunterSelectionPlanner.input(selection, new HunterSelectionPlanner.Ground(here, trail, projection.viewCells()));
        return HunterSelectionPlanner.submit(HunterSelectionPlanner.Lane.FLIGHT, () -> HunterSelectionPlanner.compute(input, projection));
    }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            String server = route.runtime().world().server();
            if (HunterMapOrders.peekSelection(server) != request.order()) return fail(FailureCode.REFUSED, "selection replaced before activation");
            if (route.lineRun().lineActive()) return Success.INSTANCE;
            HunterSelectionRegions.Data fileData = request.fileData(this::readTrail);
            HunterSelectionPlanner.Plan planned = fileData == null ? null : request.plan(() -> startPlanning(fileData));
            if (fileData == null || planned == null) request.notePlanningTick();
            HunterPlanReadiness.Verdict verdict = HunterPlanReadiness.of(new HunterPlanReadiness.Progress(fileData != null, planned != null,
                planned != null && planned.tracks().isEmpty(), request.planningTicks()));
            if (verdict == HunterPlanReadiness.Verdict.REFUSE_TIMEOUT) return fail(FailureCode.REFUSED, "the line computation took too long");
            if (verdict == HunterPlanReadiness.Verdict.REFUSE_EMPTY) {
                HunterMapOrders.takeSelection(server);
                HunterCrossRefusal.show(route, server, "no selected branch has a path");
                return fail(FailureCode.REFUSED, "no selected branch has a path");
            }
            if (verdict == HunterPlanReadiness.Verdict.WAIT) {
                if (request.planningTicks() % WAIT_LOG_TICKS == 1) route.runtime().log("SELECTION_CROSS_WAITING reason=" + (fileData == null ? "reading-trail-cells" : "computing-the-line") + " ticks=" + request.planningTicks());
                return new Running(fileData == null ? "reading the trail cells of the selection" : "computing the line");
            }
            if (!request.noteLogged()) planned.log().forEach(route.runtime()::log);
            List<HunterLineTrack> tracks = planned.tracks();
            if (request.order().dimension() != route.session().dimension()) return Success.INSTANCE;
            HunterCrossStart.Start start = HunterCrossStart.choose(route, planned, request.startTrail(route));
            if (start == null) {
                String measured = HunterCrossNoTrail.measure(route, planned, request.plannerTrail());
                route.runtime().log("SELECTION_CROSS_NO_TRAIL " + measured);
                return fail(FailureCode.REFUSED, "no band cell near the start of the line is a trail cell (" + measured + ")");
            }
            if (!route.pilot().cellInView(start.cell())) {
                if (request.approached(request.order())) return fail(FailureCode.REFUSED, "selection start still out of view after the approach (" + HunterCrossNoTrail.measure(route, planned, request.plannerTrail()) + ")");
                request.noteApproach(request.order());
                route.runtime().log("SELECTION_APPROACH cell=" + HunterCell.x(start.cell()) + "," + HunterCell.z(start.cell()) + " netherChunks=" + Math.round(start.end().distance()));
                route.pilot().approachSelection(start.cell());
                return new Running("flying to the start of the selection");
            }
            route.runtime().log("SELECTION_CROSS_START cell=" + HunterCell.x(start.cell()) + "," + HunterCell.z(start.cell()) + " end=" + start.end().trackId() + ":" + start.end().end()
                + " netherChunks=" + Math.round(start.end().distance()));
            HunterMapOrders.Order cellOrder = new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(start.branch()), route.session().dimension(), start.cell());
            request.noteCellOrder(cellOrder);
            if (!route.pilot().crossPathPending(cellOrder, request.startTrail(route))) return Success.INSTANCE;
            int waited = request.noteWaited();
            if (waited % WAIT_LOG_TICKS == 1) {
                route.runtime().log("SELECTION_CROSS_WAITING reason=path-not-computed ticks=" + waited);
                HunterMapOrders.running(server, "cross and follow selection: waiting for the path");
            }
            return new Running("waiting for the first path to be computed");
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
