package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingValue;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingRun;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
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

    private final Supplier<HunterGrid> grid;
    private final Runnable cancelOrder;
    private final Consumer<String> clearClick;


    public boolean active() { return crossing != null; }

    public void refuseOrder(String id, String reason) {
        crossText = "cross here";
        noteCrossing(id, "refused", reason);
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
        crossingRun.crossingHold().noteStayAfterUserCrossing(false);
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
        HunterDimension dimension = session.dimension();
        HunterNavigation navigation = this.navigation;
        HunterLineRun lineRun = this.lineRun;
        HunterCrossingRun crossingRun = this.crossingRun;
        HunterGrid currentGrid = grid.get();
        long cell = order.cell();
        String id = order.dimension() + ":cross-cell:" + HunterExitRegistry.text(cell);
        String refusal = order.dimension() != dimension ? "other-dimension" : !navigation.trailCell(cell) ? "not-trail"
            : navigation.trailExclusions().forbidden(cell) ? "toward-highway" : HunterPortalMaterials.refusal(player, settings);
        HunterNode node = null;
        if (refusal == null) {
            node = new HunterNode(dimension, HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.STOP, HunterNode.Square.NONE, 0,
                navigation.era(currentGrid, dimension, HunterCell.x(cell), HunterCell.z(cell)), List.of(), player.epochMs())
                .withPortalFrame(HunterNode.USER_FRAME + HunterExitRegistry.text(cell));
            node.recordDecision(HunterCrossingValue.CROSS);
            refusal = skipMemory.refusal(node);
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
            HunterTrailFronts.radius(currentGrid, player.viewDistance()));
        crossingRun.noteCrossHeading(crossHeading(branch, cell));
        if (selectionTracks != null) lineRun.planTracks(selectionTracks, HunterLineTracks.heading(selectionTracks.getFirst()), selectionText, true);
        else if (branch != null) lineRun.planLine(branch.id(), branch.line(), dimension, crossingRun.crossHeading(), cell);
        else lineRun.clearPlannedLine();
        if (branch == null && selectionTracks == null) lineRun.noteLineText("no branch here: no line");
        return null;
    }

    private double crossHeading(HunterTrailMap.Branch branch, long cell) {
        double approach = Math.atan2(HunterCell.z(cell) - navigation.z(), HunterCell.x(cell) - navigation.x());
        double tangent = branch == null ? Double.NaN : grid.get().trailMap().tangentAt(branch.id(), cell);
        if (!Double.isFinite(tangent)) return approach;
        return Math.cos(tangent - approach) < 0 ? tangent + Math.PI : tangent;
    }

    public void cancelCrossingByUser() {
        if (crossing == null) return;
        if (crossingRun.skip() != null) noteCrossing(crossing, "refused", "crossing in progress");
        else cancelCrossing();
    }

    public void driveCrossing() {
        HunterDimension dimension = session.dimension();
        HunterLineRun lineRun = this.lineRun;
        HunterCrossingRun crossingRun = this.crossingRun;
        HunterSkipMemory skipMemory = this.skipMemory;
        if (crossing == null) return;
        if (crossActive && dimension != crossFrom && passageZones.crossingsStream()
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
            String busy = requests.orderBusy();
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
        return crossingRun.crossingFailure() != null ? "crossing failed: " + crossingRun.crossingFailure() : fallback;
    }

    public boolean selectionCrossing() { return crossing != null && crossSelection; }

    public long crossCell() { return crossCell; }

    public boolean crossingOrdered(HunterNode node) { return crossing != null && node.id().equals(crossNode); }

    private HunterNode crossCurrent() {
        if (crossUserNode != null) return crossUserNode;
        return skipMemory.skipsStream().filter(known -> known.dimension() == session.dimension() && known.id().equals(crossNode)).findFirst().orElse(null);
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
        crossingRun.noteCrossHeadingNode(null);
        if (!lineRun.lineActive()) lineRun.clearPlannedLine();
        skipMemory.removeSkips(known -> known.user());
        skipMemory.force(null);
        noteCrossing(id, state, reason);
    }

    private void noteCrossing(String id, String state, String reason) {
        String key = id + ":" + state + ":" + reason;
        if (key.equals(crossNote)) return;
        crossNote = key;
        runtime.log("MAP_ORDER kind=" + (crossText.equals("cross portal") ? "cross-portal" : "cross-cell") + " portal=" + id + " state=" + state
            + " reason=" + (reason.isEmpty() ? "none" : reason));
        HunterMapOrders.go(runtime.world().server(), crossText + ": " + (reason.isEmpty() ? state : state + ": " + reason),
            state.equals("accepted") || state.equals("waiting"));
    }

    public HunterPilotCrossingOrders(Supplier<HunterGrid> grid, Runnable cancelOrder, Consumer<String> clearClick, HunterSkipMemory skipMemory, HunterCrossingRun crossingRun, HunterRouteSession session,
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
        this.clearClick = clearClick;
    }

}
