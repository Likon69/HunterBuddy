package com.hunterbuddy.behavior.hunter.route.orders;

import java.util.Map;
import java.util.function.LongPredicate;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionBand;
import com.hunterbuddy.behavior.hunter.route.line.HunterCrossHalf;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionChains;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingValue;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineRun;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTracks;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;
import java.util.function.Supplier;

public final class HunterPilotCrossingOrders {
    private final HunterSkipMemory skipMemory;
    private final HunterCrossingRun crossingRun;
    private final HunterRouteSession session;
    private final HunterLineRun lineRun;
    private final HunterNavigation navigation;
    private final HunterRouteRuntime runtime;
    private final HunterPlayerView player;
    private final HunterPassageZones passageZones;
    private final HunterBranchRequests requests;
    private final HunterSettings settings;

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
    private boolean look;
    private String lookingId;

    private final Supplier<HunterGrid> grid;
    private final Runnable cancelOrder;


    public boolean active() { return crossing != null; }

    public void refuseOrder(String id, String reason) {
        crossText = "cross here";
        noteCrossing(id, HunterOrderState.REFUSED, reason);
    }

    public void crossOrder(HunterMapOrders.Order order) {
        HunterDimension dimension = session.dimension();
        String id = order.exits().getFirst();
        HunterNode node = order.dimension() != dimension ? null : skipMemory.skipsStream().filter(known -> {
            return id.equals(known.portalFrame()) && known.dimension() == dimension && known.skip() == null;
        }).findFirst().orElse(null);
        String refusal = order.dimension() != dimension ? "other-dimension" : node == null ? "node-not-found" : HunterPortalMaterials.refusal(player, settings);
        if (refusal == null) refusal = skipMemory.refusal(node);
        if (refusal != null) {
            noteCrossing(id, HunterOrderState.REFUSED, refusal);
            return;
        }
        cancelOrder.run();
        cancelCrossing();
        crossing = id;
        crossNode = node.id();
        crossActive = false;
        crossSelected = false;
        crossText = "cross portal";
        crossFrom = dimension;
        crossingRun.crossingHold().noteStayAfterUserCrossing(false);
        crossingRun.crossingHold().noteLookOnly(false);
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

    public boolean crossPathPending(HunterMapOrders.Order order) {
        HunterDimension dimension = session.dimension();
        return cellRefusal(order, dimension) == null && skipMemory.awaitingPath(cellNode(dimension, order.cell(), grid.get()));
    }

    private String cellRefusal(HunterMapOrders.Order order, HunterDimension dimension) {
        long cell = order.cell();
        return order.dimension() != dimension ? "other-dimension" : !navigation.trailCell(cell) ? "not-trail"
            : navigation.trailExclusions().forbidden(cell) ? "toward-highway" : HunterPortalMaterials.refusal(player, settings);
    }

    private HunterNode cellNode(HunterDimension dimension, long cell, HunterGrid currentGrid) {
        HunterNode node = new HunterNode(dimension, HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.STOP, HunterNode.Square.NONE, 0,
            navigation.era(currentGrid, dimension, HunterCell.x(cell), HunterCell.z(cell)), List.of(), player.epochMs())
            .withPortalFrame(HunterNode.USER_FRAME + HunterExitRegistry.text(cell));
        node.recordDecision(HunterCrossingValue.CROSS);
        return node;
    }

    private void planHalf(HunterTrailMap.Branch branch, long cell, HunterGrid currentGrid, HunterDimension dimension) {
        HunterSelectionChains.Axis half = HunterCrossHalf.of(new HunterSelectionChains.Axis(branch.id(), branch.line(), branch.width()), cell, crossingRun.crossHeading());
        double closing = HunterLineTracks.projection(dimension, settings, player.viewDistance()).viewCells();
        LongPredicate trail = currentGrid.trailSnapshot(HunterSelectionBand.regionsAround(Map.of(half.id(), new HunterTrailMap.Branch(half.id(), null, half.cells(), half.width())), closing));
        lineRun.planLine(half, dimension, crossingRun.crossHeading(), trail);
    }

    public String crossCellOrder(HunterMapOrders.Order order) { return crossCell(order, false); }

    public String crossLookOrder(HunterMapOrders.Order order) { return crossCell(order, true); }

    private String crossCell(HunterMapOrders.Order order, boolean lookOrder) {
        HunterDimension dimension = session.dimension();
        HunterNavigation navigation = this.navigation;
        HunterLineRun lineRun = this.lineRun;
        HunterCrossingRun crossingRun = this.crossingRun;
        HunterGrid currentGrid = grid.get();
        long cell = order.cell();
        String id = order.dimension() + ":cross-cell:" + HunterExitRegistry.text(cell);
        String refusal = cellRefusal(order, dimension);
        HunterNode node = null;
        if (refusal == null) {
            node = cellNode(dimension, cell, currentGrid);
            refusal = skipMemory.refusal(node);
        }
        if (refusal != null) {
            crossText = lookOrder ? "cross here and look" : selectionTracks == null ? "cross here" : "cross and follow selection";
            look = lookOrder;
            noteCrossing(id, HunterOrderState.REFUSED, refusal);
            look = false;
            return refusal;
        }
        cancelOrder.run();
        cancelCrossing();
        look = lookOrder;
        crossUserNode = node;
        crossSelection = selectionTracks != null;
        crossCell = cell;
        crossing = id;
        crossNode = node.id();
        crossActive = false;
        crossSelected = false;
        crossText = lookOrder ? "cross here and look" : selectionTracks == null ? "cross here" : "cross and follow selection";
        crossFrom = dimension;
        crossingRun.crossingHold().noteStayAfterUserCrossing(false);
        crossingRun.crossingHold().noteLookOnly(lookOrder);
        crossingRun.noteCrossHeadingNode(node.id());
        HunterTrailMap.Branch branch = lookOrder || order.exits().isEmpty() ? null : currentGrid.trailMap().branch(order.exits().getFirst());
        crossingRun.noteCrossHeading(crossHeading(branch, cell));
        if (selectionTracks != null) lineRun.planSelection(selectionTracks, HunterLineTracks.heading(selectionTracks.getFirst()), selectionText);
        else if (branch != null) planHalf(branch, cell, currentGrid, dimension);
        else lineRun.clearPlannedLine();
        if (branch == null && selectionTracks == null && !lookOrder) lineRun.noteLineText("no branch here: no line");
        return null;
    }

    private double crossHeading(HunterTrailMap.Branch branch, long cell) {
        double approach = Math.atan2(HunterCell.z(cell) - navigation.z(), HunterCell.x(cell) - navigation.x());
        double tangent = branch == null ? Double.NaN : grid.get().trailMap().tangentAt(branch.id(), cell);
        if (!Double.isFinite(tangent)) return approach;
        return Math.cos(tangent - approach) < 0 ? tangent + Math.PI : tangent;
    }

    public void cancelCrossingByUser() {
        if (lookingId != null) endLook(HunterOrderState.CANCELLED, "");
        if (crossing == null) return;
        if (crossingRun.skip() != null) noteCrossing(crossing, HunterOrderState.REFUSED, "crossing in progress");
        else cancelCrossing();
    }

    public void driveCrossing() {
        HunterDimension dimension = session.dimension();
        if (lookingId != null) {
            driveLook(dimension);
            return;
        }
        HunterLineRun lineRun = this.lineRun;
        HunterCrossingRun crossingRun = this.crossingRun;
        HunterSkipMemory skipMemory = this.skipMemory;
        if (crossing == null) return;
        if (crossActive && dimension != crossFrom && passageZones.crossingsStream()
            .anyMatch(known -> known.from() == crossFrom && known.to() == dimension && known.candidate().equals(crossNode))) {
            finishCrossing(HunterOrderState.DONE, "crossed");
            return;
        }
        HunterCheckContext context = crossingRun.skip();
        boolean selected = context != null && context.skipNode() != null && context.skipNode().id().equals(crossNode);
        String lineText = lineRun.lineText();
        if (selected) {
            if (!crossSelected) crossingRun.noteCrossingFailure(null);
            crossSelected = true;
            noteCrossing(crossing, HunterOrderState.ACCEPTED, lineText.isEmpty() ? "crossing in progress" : "crossing in progress (" + lineText + ")");
        } else if (crossSelected) finishCrossing(dimension != crossFrom ? HunterOrderState.DONE : HunterOrderState.REFUSED, dimension != crossFrom ? "crossed" : crossFailureText("crossing failed"));
        else if (crossActive && crossingRun.crossingHold().crossingRefused()) finishCrossing(HunterOrderState.REFUSED, String.valueOf(crossingRun.crossingHold().crossingRefusal()));
        else if (crossCurrent() == null || crossCurrent().skip() != null) finishCrossing(HunterOrderState.REFUSED, crossFailureText("node-gone"));
        else if (!crossActive) {
            String busy = requests.orderBusyForUserCrossing();
            if (busy != null) {
                noteCrossing(crossing, HunterOrderState.WAITING, busy);
                return;
            }
            if (crossUserNode != null) {
                skipMemory.removeSkips(known -> known.user());
                skipMemory.retainSkip(crossUserNode);
                crossUserNode = null;
            }
            skipMemory.force(crossCurrent());
            crossActive = true;
            noteCrossing(crossing, HunterOrderState.ACCEPTED, lineText);
        }
    }

    private String crossFailureText(String fallback) {
        return crossingRun.crossingFailure() != null ? "crossing failed: " + crossingRun.crossingFailure() : fallback;
    }

    public boolean userCrossingAwaiting() { return crossing != null && crossingRun.skip() == null; }

    public boolean selectionCrossing() { return crossing != null && crossSelection; }

    public long crossCell() { return crossCell; }

    public boolean crossingOrdered(HunterNode node) { return crossing != null && node.id().equals(crossNode); }

    private HunterNode crossCurrent() {
        if (crossUserNode != null) return crossUserNode;
        return skipMemory.skipsStream().filter(known -> known.dimension() == session.dimension() && known.id().equals(crossNode)).findFirst().orElse(null);
    }

    public void cancelCrossing() {
        if (lookingId != null) endLook(HunterOrderState.CANCELLED, "");
        if (crossing != null) finishCrossing(HunterOrderState.CANCELLED, "");
    }

    public void endLookReplaced() {
        if (lookingId != null) endLook(HunterOrderState.CANCELLED, "replaced by another order");
    }

    private void driveLook(HunterDimension dimension) {
        HunterCrossingHold hold = crossingRun.crossingHold();
        if (dimension == crossFrom) endLook(HunterOrderState.DONE, "looked");
        else if (hold.crossingRefused()) {
            String blocked = String.valueOf(hold.crossingRefusal());
            runtime.log("LOOK_RETURN_BLOCKED crossing=" + lookingId + " reason=" + blocked);
            endLook(HunterOrderState.REFUSED, "return blocked: " + blocked);
        }
    }

    private void endLook(HunterOrderState state, String reason) {
        String id = lookingId;
        noteCrossing(id, state, reason);
        lookingId = null;
        look = false;
        crossingRun.crossingHold().noteLookOnly(false);
        crossingRun.crossingHold().noteStayAfterUserCrossing(false);
    }

    private void finishCrossing(HunterOrderState state, String reason) {
        String id = crossing;
        if (state == HunterOrderState.CANCELLED) lineRun.reportUnseenAfterEnd();
        boolean looked = look && state == HunterOrderState.DONE && session.dimension() != crossFrom;
        if (!looked) look = false;
        if (!looked) crossingRun.crossingHold().noteLookOnly(false);
        crossing = null;
        crossSelection = false;
        crossSelected = false;
        crossUserNode = null;
        boolean lineToFly = state == HunterOrderState.DONE && lineRun.lineToFly();
        if (!lineToFly) crossingRun.noteCrossHeadingNode(null);
        if (!lineToFly && !lineRun.lineActive()) lineRun.clearPlannedLine();
        skipMemory.removeSkips(known -> known.user());
        skipMemory.force(null);
        if (looked) {
            lookingId = id;
            noteCrossing(id, HunterOrderState.ACCEPTED, "looking: returning to the source");
        } else if (lineToFly) noteCrossing(id, HunterOrderState.CROSSED, "line to fly");
        else noteCrossing(id, state, reason);
    }

    private void noteCrossing(String id, HunterOrderState state, String reason) {
        String key = id + ":" + state.label() + ":" + reason;
        if (key.equals(crossNote)) return;
        crossNote = key;
        runtime.log("MAP_ORDER kind=" + (crossText.equals("cross portal") ? "cross-portal" : look ? "cross-look" : "cross-cell") + " portal=" + id + " state=" + state.label()
            + " reason=" + (reason.isEmpty() ? "none" : reason));
        String text = crossText + ": " + (reason.isEmpty() ? state.label() : state.label() + ": " + reason);
        if (state == HunterOrderState.REFUSED) HunterMapOrders.refuse(runtime.world().server(), text);
        else if (state.pending()) HunterMapOrders.running(runtime.world().server(), text);
        else HunterMapOrders.ended(runtime.world().server(), text);
    }

    public HunterPilotCrossingOrders(Supplier<HunterGrid> grid, Runnable cancelOrder, HunterSkipMemory skipMemory, HunterCrossingRun crossingRun, HunterRouteSession session,
                                     HunterLineRun lineRun, HunterNavigation navigation, HunterRouteRuntime runtime,
                                     HunterPlayerView player, HunterPassageZones passageZones, HunterBranchRequests requests,
                                     HunterSettings settings) {
        this.skipMemory = skipMemory;
        this.crossingRun = crossingRun;
        this.session = session;
        this.lineRun = lineRun;
        this.navigation = navigation;
        this.runtime = runtime;
        this.player = player;
        this.passageZones = passageZones;
        this.requests = requests;
        this.settings = settings;
        this.grid = grid;
        this.cancelOrder = cancelOrder;
    }

}
