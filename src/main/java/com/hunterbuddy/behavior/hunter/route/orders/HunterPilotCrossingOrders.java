package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingValue;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class HunterPilotCrossingOrders {
    private String crossing;
    private String crossNode;
    private boolean crossActive;
    private boolean crossSelected;
    private HunterNode crossUserNode;
    private HunterDimension crossFrom;
    private String crossText = "cross portal";
    private List<HunterLineTrack> selectionTracks;
    private boolean crossSelection;
    private long crossCell;
    private String selectionText = "";
    private String crossNote = "";

    private final HunterRoute route;
    private final Supplier<HunterGrid> grid;
    private final Runnable cancelOrder;
    private final Consumer<String> clearClick;

    public HunterPilotCrossingOrders(HunterRoute route, Supplier<HunterGrid> grid, Runnable cancelOrder, Consumer<String> clearClick) {
        this.route = route;
        this.grid = grid;
        this.cancelOrder = cancelOrder;
        this.clearClick = clearClick;
    }

    public boolean active() { return crossing != null; }

    public void refuseOrder(String id, String reason) {
        crossText = "cross here";
        noteCrossing(id, "refused", reason);
    }

    public void crossOrder(HunterMapOrders.Order order) {
        HunterDimension dimension = route.session().dimension();
        String id = order.exits().getFirst();
        HunterNode node = order.dimension() != dimension ? null : route.skipMemory().skipsStream().filter(known -> {
            return id.equals(known.portalFrame()) && known.dimension() == dimension && known.skip() == null;
        }).findFirst().orElse(null);
        String refusal = order.dimension() != dimension ? "other-dimension" : node == null ? "node-not-found" : HunterPortalMaterials.refusal(route.player(), route.settings());
        if (refusal == null) refusal = route.skipMemory().refusal(node);
        if (refusal != null) {
            noteCrossing(id, "refused", refusal);
            return;
        }
        cancelOrder.run();
        cancelCrossing();
        clearClick.accept("replaced");
        crossing = id;
        crossNode = node.id();
        crossActive = false;
        crossSelected = false;
        crossText = "cross portal";
        crossFrom = dimension;
        route.crossingRun().crossingHold().noteStayAfterUserCrossing(false);
    }

    public String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text) {
        selectionTracks = tracks;
        selectionText = text;
        try {
            return crossCellOrder(cellOrder);
        } finally {
            selectionTracks = null;
        }
    }

    public String crossCellOrder(HunterMapOrders.Order order) {
        HunterDimension dimension = route.session().dimension();
        HunterNavigation navigation = route.navigation();
        HunterLineRun lineRun = route.lineRun();
        HunterCrossingRun crossingRun = route.crossingRun();
        HunterGrid currentGrid = grid.get();
        long cell = order.cell();
        String id = order.dimension() + ":cross-cell:" + HunterExitRegistry.text(cell);
        String refusal = order.dimension() != dimension ? "other-dimension" : !navigation.trailCell(cell) ? "not-trail"
            : navigation.trailExclusions().forbidden(cell) ? "toward-highway" : HunterPortalMaterials.refusal(route.player(), route.settings());
        HunterNode node = null;
        if (refusal == null) {
            node = new HunterNode(dimension, HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.STOP, HunterNode.Square.NONE, 0,
                navigation.era(currentGrid, dimension, HunterCell.x(cell), HunterCell.z(cell)), List.of(), route.player().epochMs())
                .withPortalFrame(HunterNode.USER_FRAME + HunterExitRegistry.text(cell));
            node.recordDecision(HunterCrossingValue.CROSS);
            refusal = route.skipMemory().refusal(node);
        }
        if (refusal != null) {
            crossText = selectionTracks == null ? "cross here" : "cross and follow selection";
            noteCrossing(id, "refused", refusal);
            return refusal;
        }
        cancelOrder.run();
        cancelCrossing();
        clearClick.accept("replaced");
        crossUserNode = node;
        crossSelection = selectionTracks != null;
        crossCell = cell;
        crossing = id;
        crossNode = node.id();
        crossActive = false;
        crossSelected = false;
        crossText = selectionTracks == null ? "cross here" : "cross and follow selection";
        crossFrom = dimension;
        crossingRun.crossingHold().noteStayAfterUserCrossing(false);
        crossingRun.noteCrossHeadingNode(node.id());
        HunterTrailMap.Branch branch = order.exits().isEmpty() ? null : currentGrid.trailMap().branch(order.exits().getFirst());
        if (branch == null) branch = currentGrid.trailMap().nearest(new HunterGroundPoint(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5),
            HunterTrailFronts.radius(currentGrid, route.player().viewDistance()));
        crossingRun.noteCrossHeading(crossHeading(branch, cell));
        if (selectionTracks != null) lineRun.planTracks(selectionTracks, HunterLineTracks.heading(selectionTracks.getFirst()), selectionText, true);
        else if (branch != null) lineRun.planLine(branch.id(), branch.line(), dimension, crossingRun.crossHeading(), cell);
        else lineRun.clearPlannedLine();
        if (branch == null && selectionTracks == null) lineRun.noteLineText("no branch here: no line");
        return null;
    }

    private double crossHeading(HunterTrailMap.Branch branch, long cell) {
        double approach = Math.atan2(HunterCell.z(cell) - route.navigation().z(), HunterCell.x(cell) - route.navigation().x());
        double tangent = branch == null ? Double.NaN : grid.get().trailMap().tangentAt(branch.id(), cell);
        if (!Double.isFinite(tangent)) return approach;
        return Math.cos(tangent - approach) < 0 ? tangent + Math.PI : tangent;
    }

    public void cancelCrossingByUser() {
        if (crossing == null) return;
        if (route.crossingRun().skip() != null) noteCrossing(crossing, "refused", "crossing in progress");
        else cancelCrossing();
    }

    public void driveCrossing() {
        HunterDimension dimension = route.session().dimension();
        HunterLineRun lineRun = route.lineRun();
        HunterCrossingRun crossingRun = route.crossingRun();
        HunterSkipMemory skipMemory = route.skipMemory();
        if (crossing == null) return;
        if (crossActive && dimension != crossFrom && route.passageZones().crossingsStream()
            .anyMatch(known -> known.from() == crossFrom && known.to() == dimension && known.candidate().equals(crossNode))) {
            finishCrossing("done", "crossed");
            return;
        }
        HunterCheckContext context = crossingRun.skip();
        boolean selected = context != null && context.skipNode() != null && context.skipNode().id().equals(crossNode);
        String lineText = lineRun.lineText();
        if (selected) {
            if (!crossSelected) crossingRun.noteCrossingFailure(null);
            crossSelected = true;
            noteCrossing(crossing, "accepted", lineText.isEmpty() ? "crossing in progress" : "crossing in progress (" + lineText + ")");
        } else if (crossSelected) finishCrossing(dimension != crossFrom ? "done" : "refused", dimension != crossFrom ? "crossed" : crossFailureText("crossing failed"));
        else if (crossActive && crossingRun.crossingHold().crossingRefused()) finishCrossing("refused", String.valueOf(crossingRun.crossingHold().crossingRefusal()));
        else if (crossCurrent() == null || crossCurrent().skip() != null) finishCrossing("refused", crossFailureText("node-gone"));
        else if (!crossActive) {
            String busy = route.requests().orderBusy();
            if (busy != null) {
                noteCrossing(crossing, "waiting", busy);
                return;
            }
            if (crossUserNode != null) {
                skipMemory.removeSkips(known -> known.user());
                skipMemory.retainSkip(crossUserNode);
                crossUserNode = null;
            }
            skipMemory.force(crossCurrent());
            crossActive = true;
            noteCrossing(crossing, "accepted", lineText);
        }
    }

    private String crossFailureText(String fallback) {
        return route.crossingRun().crossingFailure() != null ? "crossing failed: " + route.crossingRun().crossingFailure() : fallback;
    }

    public boolean selectionCrossing() { return crossing != null && crossSelection; }

    public long crossCell() { return crossCell; }

    public boolean crossingOrdered(HunterNode node) { return crossing != null && node.id().equals(crossNode); }

    private HunterNode crossCurrent() {
        if (crossUserNode != null) return crossUserNode;
        return route.skipMemory().skipsStream().filter(known -> known.dimension() == route.session().dimension() && known.id().equals(crossNode)).findFirst().orElse(null);
    }

    public void cancelCrossing() {
        if (crossing != null) finishCrossing("cancelled", "");
    }

    private void finishCrossing(String state, String reason) {
        String id = crossing;
        crossing = null;
        crossSelection = false;
        crossSelected = false;
        crossUserNode = null;
        route.crossingRun().noteCrossHeadingNode(null);
        if (!route.lineRun().lineActive()) route.lineRun().clearPlannedLine();
        route.skipMemory().removeSkips(known -> known.user());
        route.skipMemory().force(null);
        noteCrossing(id, state, reason);
    }

    private void noteCrossing(String id, String state, String reason) {
        String key = id + ":" + state + ":" + reason;
        if (key.equals(crossNote)) return;
        crossNote = key;
        route.runtime().log("MAP_ORDER kind=" + (crossText.equals("cross portal") ? "cross-portal" : "cross-cell") + " portal=" + id + " state=" + state
            + " reason=" + (reason.isEmpty() ? "none" : reason));
        HunterMapOrders.go(route.runtime().world().server(), crossText + ": " + (reason.isEmpty() ? state : state + ": " + reason),
            state.equals("accepted") || state.equals("waiting"));
    }
}
