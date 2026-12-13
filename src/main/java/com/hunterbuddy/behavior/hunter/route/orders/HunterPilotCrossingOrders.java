package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.ExitReason;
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
import java.util.function.LongPredicate;
import java.util.function.Supplier;
import java.util.EnumSet;
import java.util.Set;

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
    private static final Set<ExitReason> TECHNICAL_INTERRUPTIONS = EnumSet.of(ExitReason.PREEMPTED, ExitReason.PAUSED, ExitReason.GUARD_LOST, ExitReason.WORLD_CHANGED);
    private HunterNode crossUserNode;
    private HunterDimension crossFrom;
    private String relocationWait;
    private String crossText = "";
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
        noteCrossing(id, HunterOrderState.REFUSED, reason, "cross here and look", true);
    }

    public String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text) { return crossSelectionOrder(cellOrder, tracks, text, navigation::trailCell); }

    public String crossSelectionOrder(HunterMapOrders.Order cellOrder, List<HunterLineTrack> tracks, String text, LongPredicate trail) {
        selectionTracks = tracks;
        selectionText = text;
        try {
            return crossCell(cellOrder, false, trail);
        } finally {
            selectionTracks = null;
        }
    }

    public boolean crossPathPending(HunterMapOrders.Order order, LongPredicate trail) {
        HunterDimension dimension = session.dimension();
        return cellRefusal(order, dimension, trail) == null && skipMemory.awaitingPath(cellNode(dimension, order.cell(), grid.get()));
    }

    private String cellRefusal(HunterMapOrders.Order order, HunterDimension dimension, LongPredicate trail) {
        long cell = order.cell();
        return order.dimension() != dimension ? "other-dimension" : !trail.test(cell) ? "not-trail"
            : navigation.trailExclusions().forbiddenWithoutArea(cell) ? "toward-highway" : materialsRefusal();
    }

    private String materialsRefusal() {
        String refusal = HunterPortalMaterials.refusal(player, settings);
        if (refusal == null || HunterPortalMaterials.obsidianRefusal(player, settings) == null) return refusal;
        HunterObsidianHold.Verdict verdict = requests.obsidianHold().current();
        return verdict.kind() == HunterObsidianHold.Kind.REFUSE ? verdict.reason() : refusal;
    }

    private HunterNode cellNode(HunterDimension dimension, long cell, HunterGrid currentGrid) {
        HunterNode node = new HunterNode(dimension, HunterCell.x(cell), HunterCell.z(cell), HunterNode.Kind.STOP, HunterNode.Square.NONE, 0,
            navigation.era(currentGrid, dimension, HunterCell.x(cell), HunterCell.z(cell)), List.of(), player.epochMs())
            .withPortalFrame(HunterNode.USER_FRAME + HunterExitRegistry.text(cell));
        node.recordDecision(HunterCrossingValue.CROSS);
        return node;
    }

    public String crossLookOrder(HunterMapOrders.Order order) { return crossCell(order, true, navigation::trailCell); }

    private String crossCell(HunterMapOrders.Order order, boolean lookOrder, LongPredicate trail) {
        HunterDimension dimension = session.dimension();
        HunterNavigation navigation = this.navigation;
        HunterLineRun lineRun = this.lineRun;
        HunterCrossingRun crossingRun = this.crossingRun;
        HunterGrid currentGrid = grid.get();
        long cell = order.cell();
        String id = order.dimension() + ":cross-cell:" + HunterExitRegistry.text(cell);
        String refusal = cellRefusal(order, dimension, trail);
        HunterNode node = null;
        if (refusal == null) {
            node = cellNode(dimension, cell, currentGrid);
            refusal = skipMemory.refusal(node);
        }
        if (refusal != null) {
            if (refusal.equals(requests.obsidianHold().current().reason())) requests.obsidianHold().consumed();
            crossText = lookOrder ? "cross here and look" : "cross and follow selection";
            look = lookOrder;
            noteCrossing(id, HunterOrderState.REFUSED, refusal);
            look = false;
            return refusal;
        }
        if (session.area() != null) {
            session.suspendArea(session.area());
            HunterMapOrders.hideArea(runtime.world().server());
        }
        lineRun.detour().yieldToOrder();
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
        crossText = lookOrder ? "cross here and look" : "cross and follow selection";
        crossFrom = dimension;
        crossingRun.crossingHold().noteStayAfterUserCrossing(false);
        crossingRun.crossingHold().noteLookOnly(lookOrder);
        crossingRun.noteCrossHeadingNode(node.id());
        HunterTrailMap.Branch branch = lookOrder || order.exits().isEmpty() ? null : currentGrid.trailMap().branch(order.exits().getFirst());
        crossingRun.noteCrossHeading(crossHeading(branch, cell));
        if (selectionTracks != null) lineRun.planSelection(selectionTracks, HunterLineTracks.heading(selectionTracks.getFirst()), selectionText);
        else lineRun.clearPlannedLine();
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
            if (!crossSelected) {
                crossingRun.noteCrossingFailure(null);
                crossingRun.noteInterruption(null);
                crossingRun.noteExpiredForUserOrder(false);
            }
            crossSelected = true;
            if (relocationWait != null) noteCrossing(crossing, HunterOrderState.WAITING, relocationWait);
            else noteCrossing(crossing, HunterOrderState.ACCEPTED, lineText.isEmpty() ? "crossing in progress" : "crossing in progress (" + lineText + ")");
        } else if (crossSelected && (technicalInterruption() || crossingRun.expiredForUserOrder())) {
            String reason = crossingRun.expiredForUserOrder() ? "check expired: the order retries" : "check interrupted: the order resumes";
            crossSelected = false;
            crossActive = false;
            crossingRun.noteCrossingFailure(null);
            crossingRun.noteInterruption(null);
            crossingRun.noteExpiredForUserOrder(false);
            skipMemory.removeSkips(known -> known.user());
            crossUserNode = cellNode(dimension, crossCell, grid.get());
            crossNode = crossUserNode.id();
            noteCrossing(crossing, HunterOrderState.WAITING, reason);
        } else if (crossSelected) finishCrossing(dimension != crossFrom ? HunterOrderState.DONE : HunterOrderState.REFUSED, dimension != crossFrom ? "crossed" : crossFailureText("crossing failed"));
        else if (crossActive && crossingRun.crossingHold().crossingRefused()) finishCrossing(HunterOrderState.REFUSED, String.valueOf(crossingRun.crossingHold().crossingRefusal()));
        else if (!crossActive && dimension != crossFrom) noteCrossing(crossing, HunterOrderState.WAITING, "other-dimension");
        else if (crossCurrent() == null || crossCurrent().skip() != null) finishCrossing(HunterOrderState.REFUSED, crossFailureText("node-gone"));
        else if (!crossActive) {
            String busy = requests.orderBusyForUserCrossing();
            if (busy != null) {
                noteCrossing(crossing, HunterOrderState.WAITING, busy);
                return;
            }
            skipMemory.removeSkips(known -> known.user());
            skipMemory.retainSkip(crossUserNode);
            crossUserNode = null;
            skipMemory.force(crossCurrent());
            crossActive = true;
            noteCrossing(crossing, HunterOrderState.ACCEPTED, lineText);
        }
    }

    private boolean technicalInterruption() {
        return TECHNICAL_INTERRUPTIONS.contains(crossingRun.interruption());
    }

    public void waitForRelocation(String reason) { relocationWait = reason; }

    public void relocationResumed() { relocationWait = null; }

    private String crossFailureText(String fallback) {
        return crossingRun.crossingFailure() != null ? "crossing failed: " + crossingRun.crossingFailure() : fallback;
    }

    public boolean releaseSelectionOrder() {
        boolean ordered = crossing != null && crossSelection;
        boolean flying = lineRun.selectionLine() && lineRun.lineActive();
        boolean detouring = lineRun.detour().heldSelection();
        if (!ordered && !flying && !detouring) return false;
        if (detouring) lineRun.detour().release("stopped");
        if (flying) lineRun.cancelLine();
        if (ordered) cancelCrossing();
        HunterMapOrders.ended(runtime.world().server(), "stopped");
        return true;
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
        noteCrossing(id, state, reason, crossText, look);
    }

    private void noteCrossing(String id, HunterOrderState state, String reason, String label, boolean looking) {
        String key = id + ":" + state.label() + ":" + reason;
        if (key.equals(crossNote)) return;
        crossNote = key;
        runtime.log("MAP_ORDER kind=" + (looking ? "cross-look" : "cross-cell") + " portal=" + id + " state=" + state.label()
            + " reason=" + (reason.isEmpty() ? "none" : reason));
        String text = label + ": " + (reason.isEmpty() ? state.label() : state.label() + ": " + reason);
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
