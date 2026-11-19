package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.mc.BlackboardEquipmentJournal;
import com.hunterbuddy.behavior.mc.EquipmentJournal;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.mc.WorldReader;
import com.hunterbuddy.behavior.mc.WearShortfall;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.stream.Collectors;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.BlockPos;

public final class HunterRoute {
    public static final Key<String> FAILURE = new Key<>("hunter-route-failure", String.class, Scope.OWNER, false);
    private static final long WAITING_TICKS = 40;
    private static final int BLOCKED_UNREAD_TICKS = 2;
    private static final int MAX_FLIGHT_ANCHOR_ATTEMPTS = 3;
    private static final long INVENTORY_FULL_LOG_TICKS = 60 * 20L;
    private static final long TRAIL_PROGRESS_TICKS = 60 * 20L;
    private static final int NEAREST_TRAIL_REACH = 64;
    private static final long NOT_SEEN = -1;
    final HunterRouteRuntime runtime;
    final HunterSettings settings;
    final WorldReader world;
    final HunterPlayerView player;
    final BaritoneBridge baritone;
    final Outputs outputs;
    final EquipmentJournal journal = new BlackboardEquipmentJournal("hunter", null);
    final HunterNavigation navigation;
    final HunterTrailFronts fronts;
    final HunterKnownPaths paths;
    final HunterHighways highways = new HunterHighways();
    private final boolean paletteChunksEnabled;
    private Double startingHeading;
    HunterModernTrail modernTrail;
    final HunterCourse course = new HunterCourse();
    final HunterPilot pilot = new HunterPilot(this);
    final Deque<Long> eraAnchors = new ArrayDeque<>();
    Long anchorReturn;
    Long returnAnchor;
    private HunterDimension dimension;
    private final Map<HunterDimension, HunterBranchState> branches = new EnumMap<>(HunterDimension.class);
    final HunterPassage passage;
    final HunterFlightDistance flightDistance = new HunterFlightDistance();
    final HunterRegear regear;
    final HunterBranchLedger ledger = new HunterBranchLedger();
    final HunterBranchChoice choice = new HunterBranchChoice(this);
    final HunterMovement movement = new HunterMovement(this);
    final HunterOwnPortals ownPortals = new HunterOwnPortals(this);
    final HunterLavaHazard lava = new HunterLavaHazard(this);
    final HunterSearchSlots search;
    final HunterPendingCells pendingCells;
    private final HunterPassageZones passageZones = new HunterPassageZones();
    HunterFrontier branchFrontier;
    final HunterLavaClearance lavaClearance;
    final HunterUserPortals userPortals;
    final Set<String> failedPortals = new HashSet<>();
    final Map<Long, Integer> approachFailures = new HashMap<>();
    Long approachKey;
    private HunterNode approachNode;
    private HunterCrossing approachCrossing;
    private BlockPos approachPoint;
    long clockTick;
    private long inventoryFullLoggedAt = Long.MIN_VALUE / 2;
    private long endSeenSince = NOT_SEEN;
    private HunterEndCause endCause = HunterEndCause.CONTINUES;
    private final HunterCrossingState crossingState;
    final List<HunterNode> skips = new ArrayList<>();
    final List<HunterCrossing> crossings = new ArrayList<>();
    final HunterSkipMemory skipMemory;
    final HunterKnowledge knowledge;
    final HunterCrossingValue crossingValue;
    final HunterPendingResult pending = new HunterPendingResult();
    String endCandidate = "";
    boolean arrival;
    String crossHeadingNode;
    String crossingFailure;

    private boolean startWindow = true;

    boolean deferOrders() {
        if (lastKnown != null || acquired || acquireFailure != null || nothingToAcquire || search.active() || frontierChosen() || anchorReturn != null || lineActive()) startWindow = false;
        return startWindow;
    }
    double crossHeading;
    List<HunterLineTrack> lineTracks = List.of();
    int lineTrack;
    final HunterLineCoverage coverage = new HunterLineCoverage();
    List<Long> lineCells = List.of();
    int lineIndex;
    private int failedTrack = -1;
    private int failedIndex = -1;
    private long coverageMarkedAt;
    double lineHeading;
    String lineText = "";
    HunterSearchState lineSnapshot;
    boolean surfaceExitPending;
    boolean stayAfterUserCrossing;

    private boolean lineFromStart;

    boolean lineActive() { return lineSnapshot != null; }
    final HunterSelectionRun selection = new HunterSelectionRun(this);

    boolean linePlanned() { return !lineCells.isEmpty(); }

    void planLine(String id, List<Long> cells, HunterDimension from, double heading, long click) {
        List<Long> oriented = new ArrayList<>(cells);
        int near = nearestIndex(oriented, click);
        long before = oriented.get(Math.max(0, near - 1)), after = oriented.get(Math.min(oriented.size() - 1, near + 1));
        if (Math.cos(Math.atan2(HunterCell.z(after) - HunterCell.z(before), HunterCell.x(after) - HunterCell.x(before)) - heading) < 0) java.util.Collections.reverse(oriented);
        oriented = new ArrayList<>(oriented.subList(nearestIndex(oriented, click), oriented.size()));
        HunterLineTrack track = HunterLineTracks.of(id, oriented, from, settings.decimal("air-arrival-blocks") / 16);
        planTracks(List.of(track), heading, "line: " + Math.round(HunterPolyline.length(track.vertices())) + " chunks, other half not flown", false);
    }

    void planTracks(List<HunterLineTrack> tracks, double heading, String text, boolean fromStart) {
        lineFromStart = fromStart;
        lineTracks = List.copyOf(tracks);
        lineTrack = 0;
        lineCells = lineTracks.getFirst().vertices();
        lineHeading = heading;
        lineText = text;
        coverage.begin(runtime.world().server(), lineTracks);
    }

    private static int nearestIndex(List<Long> cells, long target) {
        int best = 0;
        for (int at = 1; at < cells.size(); at++) {
            if (Math.hypot(HunterCell.x(cells.get(at)) - HunterCell.x(target), HunterCell.z(cells.get(at)) - HunterCell.z(target))
                < Math.hypot(HunterCell.x(cells.get(best)) - HunterCell.x(target), HunterCell.z(cells.get(best)) - HunterCell.z(target))) best = at;
        }
        return best;
    }

    void clearPlannedLine() {
        lineTracks = List.of();
        lineTrack = 0;
        lineCells = List.of();
        lineText = "";
        lineFromStart = false;
    }

    void beginLine() {
        double x = player.x() / 16;
        double z = player.z() / 16;
        int start = 0;
        for (int at = 1; !lineFromStart && at < lineCells.size(); at++) {
            if (Math.hypot(HunterCell.x(lineCells.get(at)) - x, HunterCell.z(lineCells.get(at)) - z) < Math.hypot(HunterCell.x(lineCells.get(start)) - x, HunterCell.z(lineCells.get(start)) - z)) start = at;
        }
        while (!lineFromStart && start < lineCells.size() - 1 && Math.cos(Math.atan2(HunterCell.z(lineCells.get(start)) - z, HunterCell.x(lineCells.get(start)) - x) - lineHeading) < 0) start++;
        lineSnapshot = search.state();
        pilot.beginLineTrails();
        search.begin(new HunterSearchRequest(dimension, clockTick, HunterSearchRequest.Reason.USER_LINE));
        lineIndex = start - 1;
        runtime.log("LINE_BEGIN vertices=" + lineCells.size() + " start=" + start);
        advanceLine();
    }

    void advanceLine() {
        coverage.mark(lineTrack, this::chunkLoaded);
        lineIndex++;
        failedTrack = -1;
        skipForbiddenVertices();
        while (lineIndex >= lineCells.size()) {
            coverage.endTrack(lineTrack, this::cellAnalysed, runtime::log);
            if (lineTrack + 1 >= lineTracks.size()) {
                finishLine("done: line flown");
                return;
            }
            enterTrack(lineTrack + 1);
            skipForbiddenVertices();
        }
        long vertex = lineCells.get(lineIndex);
        search.target.set(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, dimension, HunterCell.x(vertex), HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
        runtime.log("LINE_VERTEX track=" + (lineTrack + 1) + "/" + lineTracks.size() + " index=" + lineIndex + " of=" + lineCells.size());
    }

    private void skipForbiddenVertices() {
        while (lineIndex < lineCells.size() && trailExclusions().forbidden(lineCells.get(lineIndex))) {
            runtime.log("LINE_SKIP reason=forbidden vertex=" + lineIndex);
            lineIndex++;
        }
    }

    private void enterTrack(int track) {
        lineTrack = track;
        lineCells = lineTracks.get(track).vertices();
        lineIndex = 0;
        runtime.log("LINE_TRACK " + (track + 1) + "/" + lineTracks.size() + " id=" + lineTracks.get(track).id());
    }

    private boolean cellAnalysed(long cell) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && grid.cell(HunterCell.x(cell), HunterCell.z(cell)) != null;
    }

    private boolean chunkLoaded(long cell) {
        return player.loaded(new BlockPos(HunterCell.x(cell) * 16 + 8, 0, HunterCell.z(cell) * 16 + 8));
    }

    HunterLineState lineState() {
        if (lineActive()) return new HunterLineState(dimension, lineTracks, coverage.snapshot(), lineTrack, Math.max(0, lineIndex), lineHeading, lineText, false, 0);
        return pilot.selectionCrossing() && linePlanned() ? new HunterLineState(dimension, lineTracks, List.of(), 0, 0, lineHeading, lineText, true, pilot.crossCell()) : null;
    }

    private String resumePendingCrossing(HunterLineState saved) {
        try {
            return pilot.crossSelectionOrder(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.of(saved.tracks().getFirst().id()), dimension, saved.cell()), saved.tracks(), saved.text());
        } catch (RuntimeException ex) { return "map not ready: " + java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()); }
    }

    void restoreLine(HunterLineState saved) {
        if (saved == null) return;
        String reason = saved.invalid() != null ? saved.invalid() : saved.dimension() != dimension ? "other dimension" : lineActive() ? "line already active" : null;
        if (reason == null && saved.pending()) reason = resumePendingCrossing(saved);
        if (reason == null && saved.pending()) {
            runtime.log("LINE_PENDING_RESUMED tracks=" + saved.tracks().size());
            HunterMapOrders.go(runtime.world().server(), "selection resumed: waiting to cross", true);
            return;
        }
        if (reason != null) {
            runtime.log("LINE_LOST reason=" + reason);
            HunterMapOrders.go(runtime.world().server(), "selection lost: " + reason, false);
            return;
        }
        lineTracks = saved.tracks();
        lineTrack = saved.track();
        lineCells = lineTracks.get(lineTrack).vertices();
        lineHeading = saved.heading();
        lineText = saved.text();
        coverage.restore(lineTracks, saved.covered());
        lineSnapshot = search.state();
        pilot.beginLineTrails();
        search.begin(new HunterSearchRequest(dimension, clockTick, HunterSearchRequest.Reason.USER_LINE));
        lineIndex = saved.vertex() - 1;
        runtime.log("LINE_RESUMED track=" + (lineTrack + 1) + "/" + lineTracks.size() + " vertex=" + saved.vertex());
        HunterMapOrders.go(runtime.world().server(), "selection resumed " + (lineTrack + 1) + "/" + lineTracks.size(), true);
        advanceLine();
    }

    void skipLineVertex(String reason, int attempt) {
        runtime.log("LINE_SKIP reason=" + reason + " attempt=" + attempt + " vertex=" + lineIndex);
        failedTrack = -1;
        advanceLine();
    }

    void failLineVertex(String reason) {
        if (failedTrack == lineTrack && failedIndex == lineIndex) {
            skipLineVertex(reason, 2);
            return;
        }
        failedTrack = lineTrack;
        failedIndex = lineIndex;
        runtime.log("LINE_RETRY reason=" + reason + " attempt=1 vertex=" + lineIndex);
        long vertex = lineCells.get(lineIndex);
        search.target.set(new HunterSearchTarget(HunterSearchTarget.Kind.USER_LINE, dimension, HunterCell.x(vertex), HunterCell.z(vertex), "line:" + lineTrack + ":" + lineIndex, List.of("line")));
    }

    void markLineCoverage() {
        if (!lineActive() || clockTick - coverageMarkedAt < HunterPilot.PASS_TICKS) return;
        coverageMarkedAt = clockTick;
        coverage.markNear(lineTrack, player.x() / 16, player.z() / 16, player.viewDistance(), this::chunkLoaded);
    }

    void cancelLine() {
        if (lineActive()) finishLine("line cancelled");
    }

    void abandonLine(String why) {
        dropLine(why);
        HunterMapOrders.go(runtime.world().server(), "cross here: line ended: " + why, false);
    }

    void dropLine(String why) {
        pilot.observeLineTrails();
        runtime.log("LINE_END trailsSeen=" + pilot.lineTrailsSeen() + " reason=" + why);
        coverage.report(runtime.world().server(), runtime::log);
        HunterSearchState saved = lineSnapshot;
        lineSnapshot = null;
        search.end(why);
        boolean otherDimension = saved.request() != null && saved.request().dimension() != dimension;
        search.restore(otherDimension ? new HunterSearchState(null, null, null, saved.islands()) : saved);
        clearPlannedLine();
    }

    private void finishLine(String text) {
        int to = Math.min(lineIndex, lineCells.size() - 1);
        int from = Math.max(0, to - 1);
        double cap = to > from ? Math.atan2(HunterCell.z(lineCells.get(to)) - HunterCell.z(lineCells.get(from)), HunterCell.x(lineCells.get(to)) - HunterCell.x(lineCells.get(from))) : lineHeading;
        dropLine(text.startsWith("done") ? "LINE_FLOWN" : "LINE_CANCELLED");
        beginArrivalAcquisition(cap);
        HunterMapOrders.go(runtime.world().server(), "cross here: " + text, false);
    }
    HunterCheckContext skip;
    boolean crossingRefused;
    String crossingRefusal;
    boolean regearRequested;
    boolean acquired;
    boolean nothingToAcquire;
    boolean stateRestored;
    HunterRouteEnd end;
    final HunterBudget budget = new HunterBudget();
    HunterFoundSite found;
    HunterNode stopPoint;
    HunterSegment segment;
    HunterFrontier frontier;
    boolean frontierExhausted;
    private String lineReach;
    boolean legRefused;
    BlockPos target;
    private HunterGoalSource goalSource;
    private HunterBlockedMove blockedMove;
    private HunterBlockedMove anchoredFlight;
    private HunterBlockedMove attemptedFlightAnchor;
    private HunterBlockedMove refusedFlight;
    private int flightAnchorAttempts;
    Long lastKnown;
    private BlockPos returnToTrail;
    double heading;
    String result = "no private old trail available";
    String flightFailure;
    WearShortfall wearShortfall;
    FailureCode flightFailureCode;
    String acquireFailure;
    private String waiting;
    private long waitingTick;
    FlightPlan flightPlan;
    double transitBestDistance;
    private long routeTick;
    private double trailStartX = Double.NaN;
    private double trailStartZ = Double.NaN;
    private double trailMaximum;
    private double trailProven;
    private long trailGainAt = -1;
    private long trailObservedAt = -1;
    private HunterTuning measuredTuning;
    private boolean dataSuspended;
    private long suspendedRevision;
    private long suspendedCell;
    private String suspendedSegment;

    public HunterRoute(HunterRouteRuntime runtime, HunterSettings settings, WorldReader world, BaritoneBridge baritone, Outputs outputs, HunterPassage passage, HunterPlayerView player, HunterNavigation navigation) {
        this.runtime = runtime;
        search = new HunterSearchSlots(runtime::log);
        this.settings = settings;
        this.world = world;
        pendingCells = new HunterPendingCells(world);
        lavaClearance = new HunterLavaClearance(this::floorBelow,
            this::flyingUnderCeiling, () -> settings.integer("nether-lava-clearance"));
        this.baritone = baritone;
        this.outputs = outputs;
        this.passage = passage;
        this.player = Objects.requireNonNull(player);
        this.navigation = Objects.requireNonNull(navigation);
        fronts = new HunterTrailFronts(navigation.trailChunks());
        navigation.trailChunks().kind(settings.trailKind());
        skipMemory = new HunterSkipMemory(this);
        crossingState = new HunterCrossingState(settings, runtime::log);
        knowledge = new HunterKnowledge(new HunterSignalLearning(settings), new HunterCrossingCost(settings), new HunterCrossingGain(settings));
        crossingValue = new HunterCrossingValue(settings);
        paths = new HunterKnownPaths(navigation, () -> tuning().highwayTolerance(), player::viewDistance,
            () -> settings.integer("analysis-ticks"), this::clockTick, runtime::log);
        startingHeading = !player.present() ? null : Math.toRadians(player.yaw() + 90);
        heading = startingHeading == null ? 0 : startingHeading;
        paletteChunksEnabled = player.paletteChunksEnabled();
        regear = new HunterRegear(this);
        userPortals = new HunterUserPortals(settings, runtime::log, () -> runtime.world().arrival(), startOf(player));
        runtime.world().ignoreArrivalsWhile(this::botCrossing);
        switchDimension(HunterDimension.from(player.dimensionKey()));
    }

    private boolean botCrossing() { return skip != null || passage.armed(); }


    private static HunterUserPortals.Start startOf(HunterPlayerView player) {
        return player.present() ? new HunterUserPortals.Start(HunterDimension.from(player.dimensionKey()), player.x(), player.z()) : null;
    }

    HunterDimension dimension() { return dimension; }
    long clockTick() { return clockTick; }
    boolean trailAllowed(HunterGrid grid, int x, int z) {
        return selection.following() && selection.contains(HunterCell.key(x, z)) && !trailExclusions().forbidden(HunterCell.key(x, z))
            || search.active() && !search.dataUnavailable() || modernTrail != null && following() && modernTrail.unseenAllowed(this, x, z)
            || navigation.allowed(grid, dimension, x, z) || grid != null && grid.trailMap.owner(HunterCell.key(x, z)) != null;
    }
    boolean paletteChunksDisabled() { return !paletteChunksEnabled; }
    boolean netherRoofUnsupported() { return !stateRestored && nativeMode() && !baritone.elytraAvailable(); }
    boolean glidingWithoutChestplate() { return !stateRestored && world.client().player.isGliding() && noChestplate(); }
    boolean endReached() { return end != null; }
    boolean foundEnd() { return end != null && end.kind() == HunterRouteEnd.Kind.FOUND; }
    boolean endActionDisconnect() { return settings.endAction() == HunterEndAction.DISCONNECT; }
    boolean skipSelected() { return skip != null; }
    boolean portalCandidateDue() { return !stayAfterUserCrossing && !crossingHeld() && !lineActive() && noCurrentBranch() && !skipMemory.crossingPostponed() && skipMemory.best() != null; }
    boolean lateEndDue() { return !stayAfterUserCrossing && !crossingHeld() && !lineActive() && !crossingRefused && noCurrentBranch() && !skipMemory.crossingPostponed() && skipMemory.best() == null && frontierExhausted && skipMemory.lateBest() != null; }
    final HunterCrossingHold crossingHold = new HunterCrossingHold();
    void deferCrossing(TickContext ctx, HunterCheckContext check) {
        if (check.budgetAbort) {
            crossingHold.waitForRegear(runtime::log);
            if (!regearRequested) regear.request(ctx, check.detail);
        }
        if (check.unloadedPoint != null) crossingHold.waitForChunk(check.unloadedPoint, runtime::log);
    }
    boolean crossingHeld() { return crossingHold.held(world::loaded, runtime::log); }
    boolean userCrossingStayOver() { return stayAfterUserCrossing && frontiersExhausted() && openCrossing() != null; }
    boolean returnCrossingDue() { return !stayAfterUserCrossing && !crossingHeld() && !lineActive() && !crossingRefused && noCurrentBranch() && !skipMemory.crossingPostponed() && skipMemory.best() == null && frontierExhausted && openCrossing() != null; }
    boolean crossingWaitsForPlayerToLeave() {
        return !stayAfterUserCrossing && !lineActive() && !crossingRefused && noCurrentBranch() && frontierExhausted && skipMemory.crossingPostponed()
            && (skipMemory.best() != null || skipMemory.lateBest() != null || openCrossing() != null);
    }
    boolean crossingApproachDue() {
        if (stayAfterUserCrossing || crossingHeld() || lineActive()) return false;
        if (approachKey != null) return true;
        BlockPos point = crossingApproachPoint();
        if (point == null) return false;
        long key = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
        HunterGrid grid = runtime.regions().grid();
        if (!Double.isFinite(travelDistance(grid, player.x() / 16, player.z() / 16, key))) return false;
        return !approachReached(point, key);
    }
    boolean approachReached(BlockPos point, long key) {
        double safe = settings.integer("portal-stage-seconds") * settings.decimal("transit-min-speed") / 2;
        return Math.hypot(point.getX() - player.x(), point.getZ() - player.z()) <= safe
            && paths.straight(runtime.regions().grid(), dimension, player.x() / 16, player.z() / 16, key);
    }
    BlockPos crossingApproachPoint() {
        if (stayAfterUserCrossing || !noCurrentBranch()) return null;
        if (approachKey != null) return lockedApproachPoint();
        if (skipMemory.crossingPostponed()) return null;
        HunterNode node = crossingApproachNode();
        if (node != null) return approachPoint(node);
        HunterCrossing crossing = !crossingRefused && frontierExhausted ? openCrossing() : null;
        return crossing == null ? null : crossing.destination().block();
    }

    private HunterNode crossingApproachNode() {
        HunterNode node = skipMemory.best();
        return node == null && !crossingRefused && frontierExhausted ? skipMemory.lateBest() : node;
    }

    private BlockPos approachPoint(HunterNode node) {
        return new BlockPos((int) Math.floor(node.x()), player.feet().getY(), (int) Math.floor(node.z()));
    }

    void openPortalCorridor(HunterNode node) {
        if (node.square != HunterNode.Square.SEEN_PORTAL) return;
        if (passageZones.open(node, navigation, runtime.regions().grid(), vd() + HunterTrailChunks.ALLOWED_REACH)) {
            runtime.log("OFF_TRAIL_EXCEPTION_ENTERED reason=SEEN_PORTAL portal=" + node.id + " dim=" + node.dimension + " chunk=" + node.chunkX + "," + node.chunkZ);
        }
    }

    void closePortalCorridor(HunterNode node, String result) {
        if (node != null && passageZones.opened(node)) {
            runtime.log("OFF_TRAIL_EXCEPTION_EXITED reason=SEEN_PORTAL portal=" + node.id + " result=" + result + " kept=true");
        }
    }

    void startApproach() {
        approachNode = crossingApproachNode();
        approachCrossing = approachNode == null && !crossingRefused && frontierExhausted ? openCrossing() : null;
        approachPoint = approachNode != null ? approachPoint(approachNode) : approachCrossing == null ? null : approachCrossing.destination().block();
        approachKey = approachPoint == null ? null : HunterCell.key(approachPoint.getX() >> 4, approachPoint.getZ() >> 4);
    }

    void finishApproach() {
        approachKey = null;
        approachNode = null;
        approachCrossing = null;
        approachPoint = null;
    }

    private BlockPos lockedApproachPoint() {
        if (crossingRefused || approachPoint == null) return null;
        if (approachNode != null && (approachNode.skip != null || approachNode.dimension != dimension || approachNode.late && !frontierExhausted)) return null;
        if (approachCrossing != null && !approachCrossing.equals(openCrossing())) return null;
        HunterKnownPaths.Travel travel = paths.current();
        if (travel == null || travel.target != approachKey || travel.dimension != dimension || !endCandidate.isEmpty()) return approachPoint;
        double x = player.x() / 16;
        double z = player.z() / 16;
        double remaining = travel.remaining(x, z);
        HunterNode replacement = skips.stream().filter(node -> node.dimension == dimension && node.skip == null && !node.late)
            .filter(node -> approachNode == null || !node.id.equals(approachNode.id))
            .filter(node -> Math.hypot(node.x() / 16 - x, node.z() / 16 - z) < remaining)
            .filter(node -> navigation.knownLine(runtime.regions().grid(), dimension, x, z, HunterCell.key(node.chunkX, node.chunkZ)))
            .min(Comparator.comparingDouble(node -> Math.hypot(node.x() / 16 - x, node.z() / 16 - z))).orElse(null);
        if (replacement != null) {
            long previous = approachKey;
            approachNode = replacement;
            approachCrossing = null;
            approachPoint = approachPoint(replacement);
            approachKey = HunterCell.key(replacement.chunkX, replacement.chunkZ);
            double straight = Math.hypot(replacement.x() / 16 - x, replacement.z() / 16 - z);
            runtime.log("APPROACH_SWITCH from=" + HunterCell.x(previous) + "," + HunterCell.z(previous)
                + " to=" + replacement.chunkX + "," + replacement.chunkZ + " remaining=" + remaining + " straight=" + straight);
            paths.forget();
        }
        return approachPoint;
    }

    boolean knownFieldPending() {
        if (!noCurrentBranch() || approachKey != null) return false;
        choice.clearFieldPending();
        HunterNode node = stayAfterUserCrossing ? null : skipMemory.best();
        if (skipFieldPending(node)) return true;
        if (node != null) return false;
        if (!stayAfterUserCrossing && !crossingRefused && frontierExhausted) {
            choice.clearFieldPending();
            node = skipMemory.lateBest();
            if (skipFieldPending(node)) return true;
            if (node != null) return false;
        }
        return frontierFieldPending();
    }

    private boolean skipFieldPending(HunterNode node) {
        return choice.fieldPending() || node != null && Double.isNaN(nodeDistance(node));
    }

    private boolean frontierFieldPending() {
        choice.clearFieldPending();
        choice.best();
        if (!stayAfterUserCrossing && !choice.fieldPending() && !crossingRefused && frontierExhausted) ownPortals.noteOwnPortalFieldPending();
        return choice.fieldPending();
    }

    private double nodeDistance(HunterNode node) {
        return travelDistance(runtime.regions().grid(node.dimension), player.feet().getX() / 16.0, player.feet().getZ() / 16.0,
            HunterCell.key(node.chunkX, node.chunkZ));
    }
    HunterCrossing openCrossing() {
        if (crossings.isEmpty()) return null;
        HunterCrossing crossing = crossings.getLast();
        return crossing.to() == dimension ? crossing : null;
    }
    boolean pilotStatePending() { return !stateRestored; }
    boolean trailAcquired() { return acquired; }
    void beginArrivalAcquisition(double direction) {
        clearBranch();
        acquired = false;
        nothingToAcquire = false;
        acquireFailure = null;
        startingHeading = direction;
        arrival = true;
        frontierExhausted = false;
    }
    void reopenIsland(HunterSearchTarget island) {
        if (ledger.reopen(dimension, island.id())) runtime.log("BRANCH_REOPENED id=" + island.id() + " dim=" + dimension + " was=" + HunterBranchLedger.UNREACHABLE);
        search.forgetIsland(dimension, island.id());
        choice.forgetUnknownFrontiers();
        frontierExhausted = false;
    }
    boolean noTrailYet() { return true; }
    double acquisitionHeading() { return startingHeading == null ? heading : startingHeading; }
    boolean knownGroupAvailable() {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && HunterGroupLookup.find(this, HunterGroupCandidates.fromGrid(grid), HunterGroupRules.of(settings), branchIdentity(grid)).stream()
            .anyMatch(group -> flightTargetAllowed(group.point(player.feet().getY())) && dataSearchLineOnTrail(group.chunkX(), group.chunkZ()));
    }

    boolean dataFlightLineValid(double blockX, double blockZ, BlockPos point) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && navigation.knownLine(grid, dimension, blockX / 16, blockZ / 16, HunterCell.key(point.getX() >> 4, point.getZ() >> 4));
    }

    boolean dataSearchLineOnTrail(int chunkX, int chunkZ) {
        HunterGrid grid = runtime.regions().grid();
        return grid != null && navigation.knownLine(grid, dimension, player.x() / 16, player.z() / 16, HunterCell.key(chunkX, chunkZ));
    }

    String groupExclusion() { return dataSuspended ? suspendedSegment : null; }
    private boolean keepsRestoredSegment() { return segment.era() == ChunkEra.OLD_112 && navigation.trailChunks().follows(segment.era()); }
    private String branchIdentity(HunterGrid grid) {
        if (segment != null) return segment.id();
        String engaged = grid == null ? null : grid.trailMap.engaged();
        return engaged != null && grid.segments.containsKey(engaged) ? engaged : null;
    }

    void suspendForMissingData(long revision) {
        branches.put(dimension, branchState());
        suspendedCell = HunterCell.key(x(), z());
        suspendedSegment = branchIdentity(runtime.regions().grid());
        suspendedRevision = revision;
        clearBranch();
        acquired = false;
        dataSuspended = true;
        runtime.log("BRANCH_SUSPENDED reason=data-unavailable revision=" + revision + " kept=branch,exits,received,flown");
        search.begin(new HunterSearchRequest(dimension, clockTick, HunterSearchRequest.Reason.DATA_UNAVAILABLE));
    }

    boolean resumableAfterMissingData() {
        if (!dataSuspended || acquired || arrival && !acquisitionExpired() || lastKnown != null) return false;
        HunterGrid grid = runtime.regions().grid();
        boolean dataBack = grid != null && grid.perceptionRevision() != suspendedRevision
            && distance(suspendedCell) * 16 <= settings.integer("stalled-move-blocks");
        return !search.active() || dataBack;
    }

    void resumeAfterMissingData() {
        dataSuspended = false;
        search.end("DATA_RESUMED");
        runtime.log("BRANCH_RESUMED reason=data-back-or-inconclusive-search");
        logRestored(applyBranch());
    }

    void markAcquired() { acquired = true; startingHeading = null; arrival = false; returnAnchor = null; dataSuspended = false; }
    boolean returnAnchorPending() { return returnAnchor != null; }

    void armAnchorReturn() {
        anchorReturn = returnAnchor;
        returnAnchor = null;
        acquired = true;
        runtime.log("ACQUIRE_FAILED_RETURN_TO_ANCHOR anchor=" + HunterCell.x(anchorReturn) + "," + HunterCell.z(anchorReturn) + " distance=" + Math.round(distance(anchorReturn)));
    }

    boolean memoryLoaded() { return runtime.regions().memory() != null; }
    boolean acquisitionExpired() { return acquireFailure != null && acquireFailure.startsWith("TIMEOUT"); }
    BooleanSupplier nativeProbe;
    boolean nativeMode() { return nativeProbe != null ? nativeProbe.getAsBoolean() : HunterTravelTree.nativeMode(this); }
    boolean classicMode() { return !nativeMode(); }
    boolean flightReserveReached() {
        return flightPlan != null && flightPlan.budget != null
            && (flightPlan.world.countMatching(Rockets::isPlain) < flightPlan.budget.tripRockets(1, 0, false)
                || flightPlan.totalDurability() <= flightPlan.returnWear() + 16);
    }
    boolean noChestplate() {
        return !GliderSwap.isChestPiece(world.client().player.getEquippedStack(EquipmentSlot.CHEST))
            && world.countMatching(GliderSwap::isChestPiece) == 0;
    }
    void noteWearShortfall(WearShortfall shortfall) { wearShortfall = shortfall; }
    boolean flightBudgetShort() { return flightFailureCode == FailureCode.BUDGET; }
    boolean noFreeInventorySlot() { return new InventoryLayout(world).freeSlot() < 0; }

    void noteInventoryFull() {
        if (clockTick - inventoryFullLoggedAt < INVENTORY_FULL_LOG_TICKS || !noFreeInventorySlot()) return;
        inventoryFullLoggedAt = clockTick;
        runtime.log("INVENTORY_FULL");
    }
    boolean publicLegRefused() { return legRefused; }
    boolean trailMemoryMissing() { return runtime.regions().grid() == null && following(); }
    boolean traceLost() {
        return following() && modernTrail == null && trailGainAt >= 0 && routeTick - trailGainAt >= TRAIL_PROGRESS_TICKS;
    }
    boolean modernLost() {
        return !visibleContinuation() && confirmedTrailEnd() && modernTrail != null && following() && !modernTrail.unseenProbesPending(world) && !modernTrail.onlyTowardHighway()
            && (modernTrail.view() == null ? modernTrail.arrival() : modernTrail.view().lost() && endConfirmed());
    }
    boolean unseenAdvanceDue() {
        return modernTrail != null && following() && modernTrail.unseenAdvanceDue(this);
    }

    boolean visibleContinuation() {
        return modernTrail != null && modernTrail.view() != null && modernTrail.view().hasVisibleContinuation();
    }

    HunterEndCause viewEndCause() {
        HunterMapView view = modernTrail == null ? null : modernTrail.view();
        if (nativeMode()) return !pilot.endConfirmed() ? HunterEndCause.CONTINUES
            : view != null && view.onlyTowardHighway() ? HunterEndCause.CORRIDOR : HunterEndCause.OFF_TRAIL;
        if (view == null || view.hasVisibleContinuation()) return HunterEndCause.CONTINUES;
        if (modernTrail.unseenCorridor(this)) return HunterEndCause.CORRIDOR;
        if (view.endAtBorder() || modernTrail.unseenProbesPending(world)) return HunterEndCause.CONTINUES;
        if (modernTrail.probesConfirmed(this)) return HunterEndCause.OFF_TRAIL;
        if (!view.lost()) return view.endCause();
        return HunterEndCause.CONTINUES;
    }
    private ChunkEra eraOf(long cell) {
        return navigation.era(runtime.regions().grid(), dimension, HunterCell.x(cell), HunterCell.z(cell));
    }
    private boolean inCorridor(long cell) {
        return highways.distance(dimension, cell) <= settings.integer("modern-highway-corridor");
    }
    private boolean endConfirmed() {
        return endSeenSince != NOT_SEEN && clockTick - endSeenSince >= settings.integer("trail-end-confirm-ticks");
    }

    boolean confirmedTrailEnd() { return nativeMode() ? pilot.endConfirmed() : modernTrail != null && modernTrail.probesConfirmed(this); }
    boolean trailEndSeenAhead() {
        if (nativeMode()) return following() && pilot.endConfirmed() && endCause == HunterEndCause.OFF_TRAIL && endConfirmed();
        return following() && confirmedTrailEnd() && endCause == HunterEndCause.OFF_TRAIL && modernTrail != null && !modernTrail.unseenProbesPending(world) && !modernTrail.view().lost() && endConfirmed();
    }
    boolean trailEndInCorridor() {
        return following() && endCause == HunterEndCause.CORRIDOR && modernTrail != null
            && (modernTrail.unseenCorridor(this) || !modernTrail.unseenProbesPending(world)) && endConfirmed();
    }
    boolean modernOnlyTowardHighway() { return modernTrail != null && following() && modernTrail.onlyTowardHighway(); }
    boolean modernEscapeDue() { return modernTrail != null && following()
        && modernTrail.approach() > settings.integer("modern-approach-chunks") * 16.0
        && (modernTrail.returning() || modernTrail.approachStart() != null && modernTrail.escapeAvailable()); }
    boolean modernApproachExhausted() { return modernTrail != null && following()
        && modernTrail.approach() > settings.integer("modern-approach-chunks") * 16.0 && !modernTrail.returning()
        && (modernTrail.approachStart() == null || !modernTrail.escapeAvailable()); }
    boolean returningToAnchor() { return anchorReturn != null; }
    boolean frontierChosen() { return frontier != null; }
    boolean branchOnHighway() { return following() && segment != null && highways.follows(dimension, segment, tuning()); }
    boolean following() { return lastKnown != null && anchorReturn == null && !frontierChosen(); }
    boolean stopPointDue() {
        if (!following()) return false;
        stopPoint = nearestStopPoint();
        return stopPoint != null;
    }
    boolean inspectionPending() { return stopPoint != null || following() && nearestStopPoint() != null; }
    private HunterNode nearestStopPoint() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return null;
        return grid.nodes.values().stream().filter(node -> node.kind == HunterNode.Kind.STOP && !node.inspected && node.dimension == dimension)
            .filter(node -> distance(HunterCell.key(node.chunkX, node.chunkZ)) < settings.integer("stop-approach"))
            .min(Comparator.comparingDouble(node -> distance(HunterCell.key(node.chunkX, node.chunkZ)))).orElse(null);
    }
    boolean otherDimensionBranchesOpen() { return !stayAfterUserCrossing && !crossingRefused && noCurrentBranch() && frontierExhausted && ownPortals.nearestUnused() != null; }
    boolean frontiersExhausted() { return noCurrentBranch() && frontierExhausted; }
    boolean overworldTrailExhausted() { return frontierExhausted && pilot.noOpenExits(HunterDimension.OVERWORLD); }
    boolean noBranch() { return true; }
    private boolean noCurrentBranch() { return lastKnown == null && !frontierChosen(); }

    void refresh(long tick) {
        routeTick = tick;
        measuredTuning = settings.tuning();
        if (player.present()) userPortals.observe(HunterDimension.from(player.dimensionKey()), player.x(), player.z());
        if (passageZones.refresh(navigation, dimension, vd(), crossings, runtime.regions().grid(), runtime::log)) paths.invalidate();
    }
    void waiting(String reason, long tick) { waiting = reason; waitingTick = tick; }
    String waiting(long tick) { return waiting != null && tick - waitingTick <= WAITING_TICKS ? waiting : null; }

    String stage() {
        if (returningToAnchor()) return "RETURN";
        if (frontierChosen()) return "TRANSIT";
        return following() ? "FOLLOW" : "SELECT";
    }

    void switchDimension(HunterDimension nextDimension) {
        HunterDimension previous = dimension;
        surfaceExitPending = false;
        if (previous != null) branches.put(previous, branchState());
        clearBranch();
        resetFlightAnchor();
        pendingCells.clear();
        acquired = false;
        frontierExhausted = false;
        choice.forgetUnknownFrontiers();
        ledger.wakeAll();
        dimension = nextDimension;
        if (previous != null && previous != dimension) runtime.log("ROUTE_DIMENSION_SWITCH from=" + previous + " to=" + dimension);
        if (stateRestored) logRestored(applyBranch());
    }

    void completeReturn(HunterCrossing crossing) {
        if (dimension != crossing.from()) switchDimension(crossing.from());
        arrival = false;
        markAcquired();
        ledger.wakeAll();
        if (crossings.removeIf(known -> known.id().equals(crossing.id()))) runtime.log("CROSSING_RETURNED crossing=" + crossing.id());
    }

    HunterPilotState pilotState() {
        Map<HunterDimension, HunterBranchState> snapshot = new EnumMap<>(branches);
        if (dimension != null && !dataSuspended) snapshot.put(dimension, branchState());
        return new HunterPilotState(1, choice.attempts(), ledger.deferrals(clockTick), snapshot, runtime.found().reported(), skips.stream().filter(node -> !node.user()).map(node -> HunterSkip.at(node, clockTick)).toList(), crossings, false, endCandidate, ledger.ends(), learningState(), lineSnapshot != null ? lineSnapshot : search.state(), userPortals.snapshot(), pilot.exitState(), selection.plan(), lineState());
    }

    private HunterLearningState learningState() {
        return new HunterLearningState(knowledge.learning().snapshot(), knowledge.cost().snapshot(), pending.node(), pending.classes());
    }

    boolean crossingResultKnown() { return pending.resolved(); }
    void trailFoundAfterCrossing() { pending.succeed(); }
    void nothingFoundAfterCrossing() { pending.fail(); }

    void restore(HunterPilotState state) {
        knowledge.learning().restore(state.learning().betas());
        knowledge.cost().restore(state.learning().durations());
        pending.restore(state.learning().pendingNode(), state.learning().pendingClasses());
        runtime.found().restore(state.reportedSites());
        choice.restoreAttempts(state.attempts());
        ledger.restore(state.deferrals(), state.ends(), clockTick);
        branches.clear();
        branches.putAll(state.branches());
        skips.clear();
        state.skips().stream().map(skip -> skip.node(clockTick)).forEach(skips::add);
        crossings.clear();
        crossings.addAll(state.crossings());
        endCandidate = state.endCandidate();
        search.restore(state.search());
        userPortals.restore(state.userPortals());
        pilot.restoreExits(state.exits());
        arrival = false;
        clearBranch();
        acquired = false;
        frontierExhausted = false;
        String restored = applyBranch();
        stateRestored = true;
        logRestored(restored);
        selection.restore(state.selection());
        restoreLine(state.line());
    }

    private HunterBranchState branchState() {
        return new HunterBranchState(acquired, segment, heading, lastKnown, frontier, modernTrail == null ? 0 : modernTrail.followed(),
            modernTrail == null ? null : modernTrail.snapshot(clockTick), savedAt(), trailProgress());
    }

    private HunterTrailProgress trailProgress() {
        return new HunterTrailProgress(Double.isNaN(trailStartX) ? null : trailStartX, Double.isNaN(trailStartZ) ? null : trailStartZ,
            trailMaximum, trailProven, trailGainAt < 0 ? null : clockTick - trailGainAt, trailObservedAt < 0 ? null : clockTick - trailObservedAt);
    }

    private void restoreTrailProgress(HunterTrailProgress progress) {
        trailStartX = progress.startX() == null ? Double.NaN : progress.startX();
        trailStartZ = progress.startZ() == null ? Double.NaN : progress.startZ();
        trailMaximum = progress.maximum();
        trailProven = progress.proven();
        trailGainAt = progress.gainAge() == null ? -1 : clockTick - progress.gainAge();
        trailObservedAt = progress.observedAge() == null ? -1 : clockTick - progress.observedAge();
    }

    private Long savedAt() {
        if (!following() || skip != null || !player.present() || HunterDimension.from(player.dimensionKey()) != dimension) return null;
        return HunterCell.key(x(), z());
    }

    private String applyBranch() {
        HunterBranchState branch = branches.get(dimension);
        if (branch == null || !branch.acquired()) return "ACQUIRE";
        acquired = branch.acquired();
        startingHeading = null;
        segment = branch.segment();
        heading = branch.heading();
        lastKnown = branch.lastKnown();
        frontier = branch.frontier();
        eraAnchors.clear();
        boolean resumed = false;
        if (lastKnown != null) {
            eraAnchors.addLast(lastKnown);
            if (branch.follower() != null && branch.follower().valid()) {
                resumed = branch.at() != null && distance(branch.at()) <= vd() + 2;
                long shift = resumed ? clockTick - branch.follower().clock() : 0;
                modernTrail = HunterModernTrail.restore(settings, branch.follower(), branch.followed(), shift);
                if (resumed) modernTrail.resumeView(branch.follower(), shift, runtime.regions().grid(), dimension, navigation, tuning());
                if (resumed && branch.progress() != null && branch.progress().valid()) restoreTrailProgress(branch.progress());
            } else {
                if (branch.follower() != null) runtime.log("PILOT_STATE_FOLLOWER_DROPPED dimension=" + dimension);
                modernTrail = new HunterModernTrail(settings, heading);
                modernTrail.restoreFollowed(branch.followed());
            }
            if (segment != null && !keepsRestoredSegment()) segment = null;
        }
        if (lastKnown == null && frontier == null) {
            clearBranch();
            acquired = false;
            return "ACQUIRE";
        }
        if (lastKnown != null && !resumed && distance(lastKnown) > vd() + 2) {
            returnAnchor = lastKnown;
            acquired = false;
            runtime.log("PILOT_STATE_RETURN_DEFERRED anchor=" + HunterCell.x(lastKnown) + "," + HunterCell.z(lastKnown) + " distance=" + Math.round(distance(lastKnown)));
            return "ACQUIRE";
        }
        return "CONTINUE";
    }

    private void logRestored(String restored) {
        HunterBranchState branch = branches.get(dimension);
        Long at = branch == null ? null : branch.at();
        runtime.log("PILOT_STATE_RESTORED dimension=" + dimension + " case=" + restored + " stage=" + stage() + " lastKnown=" + lastKnown
            + " at=" + (at == null ? "null" : Math.round(distance(at))));
    }

    void beginLineReach(HunterFrontier branch) {
        lineReach = branch.id();
        runtime.log("OFF_TRAIL_EXCEPTION_ENTERED reason=BRANCH_REACH branch=" + branch.id() + " dim=" + dimension);
    }

    boolean lineReachActive() { return lineReach != null; }

    void endLineReach() {
        if (lineReach == null) return;
        runtime.log("OFF_TRAIL_EXCEPTION_EXITED reason=BRANCH_REACH branch=" + lineReach);
        lineReach = null;
    }

    void clearBranch() {
        HunterGrid mapGrid = runtime.regions().grid();
        if (mapGrid != null) mapGrid.trailMap.release();
        movement.reset();
        blockedMove = null;
        endSeenSince = NOT_SEEN;
        endLineReach();
        returnToTrail = null;
        stopPoint = null;
        branchFrontier = null;
        segment = null;
        modernTrail = null;
        eraAnchors.clear();
        anchorReturn = null;
        returnAnchor = null;
        lastKnown = null;
        endCause = HunterEndCause.CONTINUES;
        crossingState.reset();
        frontier = null;
        choice.reset();
        target = null;
        legRefused = false;
        resetTrailProgress();
        transitBestDistance = Double.POSITIVE_INFINITY;
    }

    ChunkEra era() {
        HunterGrid grid = runtime.regions().grid();
        int old = 0;
        int modern = 0;
        for (long anchor : eraAnchors) {
            ChunkEra era = navigation.era(grid, dimension, HunterCell.x(anchor), HunterCell.z(anchor));
            if (era == ChunkEra.OLD_112) old++;
            if (era == ChunkEra.MODERN_STORED) modern++;
        }
        if (old != modern) return old > modern ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED;
        return lastKnown != null && navigation.era(grid, dimension, HunterCell.x(lastKnown), HunterCell.z(lastKnown)) == ChunkEra.MODERN_STORED
            ? ChunkEra.MODERN_STORED : ChunkEra.OLD_112;
    }

    int vd() { HunterGrid grid = runtime.regions().grid(); return grid == null || grid.measuredVd == 0 ? 4 : grid.measuredVd; }
    int x() { return player.feet().getX() >> 4; }
    int z() { return player.feet().getZ() >> 4; }
    HunterTuning tuning() {
        if (measuredTuning == null) measuredTuning = settings.tuning();
        return measuredTuning;
    }
    double distance(long key) { return Math.hypot(HunterCell.x(key) - x(), HunterCell.z(key) - z()); }

    void select(HunterSegment chosen, double direction) {
        segment = chosen;
        runtime.regions().grid().trailMap.release();
        choice.forgetUnknownFrontiers();
        heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(this::distance)).orElseThrow();
        runtime.regions().grid().trailMap.select(chosen.id(), lastKnown, direction);
        modernTrail = new HunterModernTrail(settings, heading, arrival);
        eraAnchors.clear();
        eraAnchors.addLast(lastKnown);
        resetTrailProgress();
        frontierExhausted = false;
        runtime.log("FOLLOW segment=" + segment.id() + " heading=" + heading + " vd=" + vd());
    }

    void selectBand(long center, double direction) {
        segment = null;
        choice.forgetUnknownFrontiers();
        heading = direction;
        lastKnown = center;
        modernTrail = new HunterModernTrail(settings, direction, arrival);
        eraAnchors.clear();
        eraAnchors.addLast(lastKnown);
        resetTrailProgress();
        frontierExhausted = false;
        runtime.log("ACQUIRE_BAND era=" + era() + " center=" + HunterCell.x(center) + "," + HunterCell.z(center)
            + " heading=" + Math.toDegrees(heading));
        seedBranch(center);
    }

    void resumeBand(long center, double direction) {
        segment = null;
        heading = direction;
        lastKnown = center;
        modernTrail = new HunterModernTrail(settings, direction, arrival);
        eraAnchors.clear();
        eraAnchors.addLast(center);
        resetTrailProgress();
        frontierExhausted = false;
    }

    void retrySeed() {
        long current = HunterCell.key(x(), z());
        if (eraOf(current).trail()) seedBranch(current);
        else if (lastKnown != null && eraOf(lastKnown).trail()) seedBranch(lastKnown);
    }

    private Double towardFront(HunterGrid grid, long center) {
        fronts.refresh(grid, HunterCell.key(x(), z()), HunterTrailFronts.radius(grid, player.viewDistance()));
        if (fronts.held()) return null;
        HunterFrontPath.Found found = HunterFrontPath.search(new HunterFrontTerrain(this, grid), center, null);
        Optional<Long> end = found.path().isEmpty() ? nearestBeyond(found) : Optional.of(found.path().getLast());
        return end.filter(cell -> cell != center).map(cell -> Math.atan2(HunterCell.z(cell) - HunterCell.z(center), HunterCell.x(cell) - HunterCell.x(center))).orElse(null);
    }

    private String seedCensus(HunterGrid grid, long center) {
        return new HunterSeedCensus(navigation, runtime.regions(), dimension).describe(grid, center, HunterCell.key(x(), z()));
    }

    private static Optional<Long> nearestBeyond(HunterFrontPath.Found found) {
        return found.others().stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).map(HunterFrontPath.Other::cell);
    }

    private HunterTrailMap.Branch seedBranch(long center, BiPredicate<HunterTrailMap, HunterGroundPoint> alreadyCovered, String coveredReason, Double followed) {
        HunterGrid grid = runtime.regions().grid();
        HunterGroundPoint here = new HunterGroundPoint(player.x() / 16, player.z() / 16);
        if (grid == null) { runtime.log("MAP_SEED_SKIPPED reason=grid-unavailable"); return null; }
        if (alreadyCovered.test(grid.trailMap, here)) { runtime.log("MAP_SEED_SKIPPED reason=" + coveredReason); return null; }
        grid.trailMap.residentRegions(grid.regions.keySet());
        HunterTrailExclusions exclusions = trailExclusions();
        HunterTrailSeed.Reach reach = new HunterTrailSeed.Reach(HunterCell.key(x(), z()), player.viewDistance());
        LongPredicate trail = cell -> eraOf(cell).trail() && !exclusions.forbidden(cell);
        Set<Long> cells = HunterTrailSeed.component(center, reach, trail);
        Set<Long> corridor = followed == null ? Set.of()
            : HunterTrailSeed.component(center, reach, trail.and(HunterTrailSeed.corridor(center, followed, grid.trailMap.width() / 2)));
        Double toward = towardFront(grid, center);
        if (toward == null) { runtime.log("MAP_SEED_SKIPPED reason=no-front-or-hold cells=" + cells.size() + " " + seedCensus(grid, center)); return null; }
        HunterTrailSeed.Fit fit = HunterTrailSeed.fit(cells, grid.trailMap.followedHeading() == null ? acquisitionHeading() : toward);
        if (fit == null) { runtime.log("MAP_SEED_SKIPPED reason=insufficient-known-trail cells=" + cells.size()); return null; }
        boolean continues = followed != null && HunterTrailSeed.reachesAhead(corridor, reach)
            && HunterTrailSeed.apart(fit.direction().axis(), followed, Math.toRadians(settings.decimal("crossing-angle")));
        HunterTrailSeed.Fit aligned = continues ? HunterTrailSeed.fit(corridor, followed, true) : null;
        if (aligned != null) fit = aligned;
        continues = aligned != null;
        HunterTrailMap.Branch seeded = grid.trailMap.seed(fit.line(), fit.width(), here);
        if (seeded == null) { runtime.log("MAP_SEED_SKIPPED reason=seed-region-or-overlap " + seedCensus(grid, center)); return null; }
        runtime.log("MAP_SEED id=" + seeded.id() + " cells=" + fit.cells() + " line=" + seeded.line().size() + " width=" + fit.width()
            + " axis=" + Math.round(Math.toDegrees(fit.direction().axis())) + " sense=" + Math.round(Math.toDegrees(fit.direction().sense()))
            + " toward=" + Math.round(Math.toDegrees(toward)) + " look=" + Math.round(Math.toDegrees(acquisitionHeading()))
            + " followed=" + (followed == null ? "none" : Math.round(Math.toDegrees(followed))) + " corridor=" + corridor.size() + " continues=" + continues);
        return seeded;
    }

    private void seedBranch(long center) {
        seedBranch(center, HunterTrailMap::covers, "branch-already-covers-player", null);
    }

    void reengageBranch(long offTicks) {
        HunterGrid grid = runtime.regions().grid();
        long center = HunterCell.key(x(), z());
        if (grid == null || !eraOf(center).trail()) return;
        String from = grid.trailMap.engaged();
        Double followed = grid.trailMap.followedHeading();
        HunterTrailMap.Branch seeded = seedBranch(center, HunterTrailMap::under, "branch-under-player", followed);
        if (seeded != null) runtime.log("MAP_REENGAGE from=" + from + " to=" + seeded.id() + " offTicks=" + offTicks);
    }

    void aim(long key, TickContext ctx) {
        aim(navigation.point(key, player.feet().getY()), ctx);
    }

    void noteGoal(HunterGoalSource source, BlockPos target) {
        if (source == goalSource) return;
        goalSource = source;
        runtime.log("GOAL source=" + source + " target=" + target.getX() + "," + target.getY() + "," + target.getZ());
    }

    void aim(BlockPos destination, TickContext ctx) {
        checkRefusedFlight(destination);
        if (blockedMove != null && !blockedMove.matches(destination)) blockedMove = null;
        HunterGrid grid = runtime.regions().grid();
        if (!trailAllowed(grid, destination.getX() >> 4, destination.getZ() >> 4)) {
            refuseOffTrail(grid, destination);
            return;
        }
        navigation.noteZoneUse(grid, dimension, destination.getX() >> 4, destination.getZ() >> 4);
        if (navigation.publicLeg(dimension, player.feet(), destination, tuning())) {
            result = "public highway leg refused";
            legRefused = true;
            target = null;
            runtime.log("PUBLIC_LEG_REFUSED target=" + destination.toShortString());
            return;
        }
        if (attemptedFlightAnchor != null && !attemptedFlightAnchor.matches(destination)) resetFlightAnchor();
        target = destination;
        if (search.active()) noteGoal(HunterGoalSource.SEARCH, target);
        else if (frontierChosen() || returningToAnchor() || returnToTrailDue()) noteGoal(HunterGoalSource.BACKTRACK, target);
        else if (!following()) noteGoal(HunterGoalSource.BRANCH, target);
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, "hunter " + stage() + " " + target.toShortString());
    }

    private void refuseOffTrail(HunterGrid grid, BlockPos destination) {
        result = "off-trail target refused";
        legRefused = true;
        target = null;
        runtime.log("OFF_TRAIL_REFUSED target=" + destination.toShortString() + " nearestTrail="
            + navigation.trailDistance(grid, dimension, destination.getX() >> 4, destination.getZ() >> 4, NEAREST_TRAIL_REACH));
    }

    int approachFailures(HunterNode node) { return approachFailures.getOrDefault(HunterCell.key(node.chunkX, node.chunkZ), 0); }

    double travelDistance(HunterGrid grid, double x, double z, long key) {
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap.contains(current) && grid.trailMap.contains(key)) return graphDistance(grid, current, key);
        if (paths.straight(grid, dimension, x, z, key)) return distance(key);
        return paths.fieldLength(grid, dimension, x, z, key);
    }

    double travelDistance(HunterGrid grid, double x, double z, long key, Long2ByteMap cells) {
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap.contains(current) && grid.trailMap.contains(key)) return graphDistance(grid, current, key);
        if (paths.straight(grid, dimension, x, z, key, cells)) return distance(key);
        return paths.fieldLength(grid, dimension, x, z, key);
    }

    private double graphDistance(HunterGrid grid, long from, long to) {
        HunterPathResult<List<Long>> path = grid.trailMap.path(from, to, cell -> inCorridor(cell) || userPortalCell(cell));
        return path instanceof HunterPathResult.Ready<List<Long>> ready ? HunterPolyline.length(ready.value()) : Double.POSITIVE_INFINITY;
    }

    boolean frontierTowardHighway(HunterFrontier frontier) {
        HunterGrid grid = runtime.regions().grid();
        HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap.branch(frontier.segment());
        List<Long> line = branch == null ? List.of(frontier.target(), navigation.ahead(frontier.target(), frontier.heading(), HunterPredictionAdvance.MAX_BLOCKS / 16))
            : grid.trailMap.oriented(branch, frontier.target());
        HunterTrailExclusions exclusions = trailExclusions();
        return exclusions.towardHighway(line) || userPortalCell(frontier.target())
            || line.size() > 1 && !exclusions.allowedStep(line.getFirst(), line.get(1));
    }

    String unreachableReason(long key) { return paths.blocked(); }

    HunterPathResult<Long> travelWaypoint(long key, String label) {
        HunterPathResult<Long> waypoint = plannedWaypoint(key, label);
        if (waypoint instanceof HunterPathResult.Ready<Long> ready && ready.value() != null) {
            checkFlightPath(navigation.point(ready.value(), player.feet().getY()));
        }
        return waypoint;
    }

    private HunterPathResult<Long> plannedWaypoint(long key, String label) {
        HunterGrid grid = runtime.regions().grid();
        double x = player.x() / 16;
        double z = player.z() / 16;
        long current = HunterCell.key((int) Math.floor(x), (int) Math.floor(z));
        if (grid != null && grid.trailMap.contains(current) && grid.trailMap.contains(key)) {
            HunterPathResult<List<Long>> graph = grid.trailMap.path(current, key, cell -> inCorridor(cell) || userPortalCell(cell));
            return graph.map(line -> line.get(Math.min(line.size() - 1, Math.max(1, (int) Math.ceil(settings.decimal("native-advance-distance") / 16)))));
        }
        HunterKnownPaths.Travel previous = paths.current();
        HunterPathResult<HunterKnownPaths.Travel> result = paths.travel(new HunterPathQuery(grid, dimension, new HunterGroundPoint(x, z), key));
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> && modernTrail != null && grid != null
            && (!navigation.knowledge(grid, dimension, current).trail()
                || modernTrail.view() != null && modernTrail.view().state() == HunterMapView.EndState.OFF_BRANCH)) {
            modernTrail.route(this);
            Long returnPoint = modernTrail.recoveryTarget(grid, dimension, navigation, player.x(), player.z());
            if (returnPoint != null) {
                returnToTrail = navigation.point(returnPoint, player.feet().getY());
                return new HunterPathResult.Ready<>(returnPoint);
            }
        }
        if (result instanceof HunterPathResult.None<HunterKnownPaths.Travel> none)
            runtime.log("TRAVEL_UNREACHABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key) + " reason=" + none.reason().label());
        if (!(result instanceof HunterPathResult.Ready<HunterKnownPaths.Travel> ready)) return result.map(travel -> key);
        HunterKnownPaths.Travel travel = ready.value();
        if (travel != previous) runtime.log(label + " length=" + Math.round(travel.length * 10) / 10.0 + " straight=" + travel.straight
            + " waypoints=" + travel.segments + " highway=" + Math.round(paths.highwayClearance(travel)));
        Long waypoint = paths.waypoint(grid, x, z, player.feet(), tuning());
        if (waypoint != null) navigation.noteZoneUse(grid, dimension, HunterCell.x(waypoint), HunterCell.z(waypoint));
        return new HunterPathResult.Ready<>(waypoint);
    }

    void noteBlockedFlight(BlockPos goal, HunterPathReason reason) {
        if (rejectedFlight(goal) != null || blockedMove != null && blockedMove.matches(goal)) return;
        blockedMove = new HunterBlockedMove(goal.toImmutable(), reason, clockTick);
        runtime.log("CARROT_BLOCKED reason=" + reason.label() + " target=" + goal.toShortString());
    }

    void checkFlightPath(BlockPos stepTarget) {
        checkRejectedFlight(stepTarget);
        if (blockedMove == null) return;
        HunterBlockedMove blocked = blockedMove;
        blockedMove = null;
        if (blocked.matches(stepTarget)) throw blocked.reason().failure();
    }

    void checkRejectedFlight(BlockPos stepTarget) {
        checkRefusedFlight(stepTarget);
        HunterBlockedMove rejected = rejectedFlight(stepTarget);
        if (rejected != null) throw rejected.reason().failure();
    }

    void retargetFlight(BlockPos goal) {
        if (target != null && !HunterBlockedMove.sameColumn(target, goal)) target = null;
        if (blockedMove != null && !blockedMove.matches(goal)) blockedMove = null;
        if (anchoredFlight != null && !anchoredFlight.matches(goal)) anchoredFlight = null;
    }

    boolean flightPathBlocked() {
        return blockedMove != null && blockedMove.matches(flightTarget()) && rejectedFlight(flightTarget()) == null
            && clockTick - blockedMove.notedAt() > BLOCKED_UNREAD_TICKS;
    }

    boolean blockedFlightHeld(Sensors sensors) {
        return anchoredFlight != null && anchoredFlight.matches(flightTarget()) && anchorStanding(sensors);
    }

    boolean blockedFlightControlDue(Sensors sensors) {
        return sensors.gliding() && (flightPathBlocked() || attemptedFlightAnchor != null && attemptedFlightAnchor.matches(flightTarget()))
            || refusedFlight != null && flightTarget() == null;
    }

    boolean blockedFlightControlRequired(Sensors sensors) { return blockedFlightHeld(sensors) || blockedFlightControlDue(sensors); }

    boolean anchorStanding(Sensors sensors) {
        return sensors.onGround() && !sensors.gliding() && HunterGroundBelow.drySupportUnderfoot(world);
    }

    boolean flightAnchorExhausted() { return flightAnchorAttempts >= MAX_FLIGHT_ANCHOR_ATTEMPTS; }

    boolean flightTargetRefused() { return !flightTargetAllowed(flightTarget()); }

    boolean flightTargetAllowed(BlockPos point) { return refusedFlight == null || !refusedFlight.matches(point); }

    HunterBlockedMove beginBlockedFlightAnchor() {
        if (attemptedFlightAnchor == null || !attemptedFlightAnchor.matches(blockedMove.target())) resetFlightAnchor();
        attemptedFlightAnchor = blockedMove;
        flightAnchorAttempts++;
        runtime.log("FLIGHT_PATH_ANCHOR attempt=" + flightAnchorAttempts + " reason=" + blockedMove.reason().label()
            + " target=" + blockedMove.target().toShortString());
        return attemptedFlightAnchor;
    }

    void finishBlockedFlightAnchor(HunterBlockedMove attempted, ExitReason reason) {
        anchoredFlight = null;
        if (reason == ExitReason.COMPLETED) {
            anchoredFlight = attempted;
            blockedMove = null;
            return;
        }
        runtime.log("FLIGHT_PATH_ANCHOR_FAILED attempt=" + flightAnchorAttempts + " target=" + attempted.target().toShortString()
            + " reason=" + reason);
        if (!attempted.matches(flightTarget())) return;
        blockedMove = new HunterBlockedMove(attempted.target(), attempted.reason(), clockTick);
        if (flightAnchorExhausted()) {
            refusedFlight = blockedMove;
            blockedMove = null;
        }
    }

    HunterBlockedMove rejectedFlight(BlockPos point) {
        if (refusedFlight != null && refusedFlight.matches(point)) return refusedFlight;
        return anchoredFlight != null && anchoredFlight.matches(point) ? anchoredFlight : null;
    }

    private void checkRefusedFlight(BlockPos point) {
        if (!flightTargetAllowed(point))
            throw new OperationFailure(FailureCode.REFUSED, "flight target refused after bounded air anchor attempts: " + point.toShortString());
    }

    private void resetFlightAnchor() {
        anchoredFlight = null;
        attemptedFlightAnchor = null;
        refusedFlight = null;
        flightAnchorAttempts = 0;
    }

    private BlockPos flightTarget() { return target == null && flightPlan != null ? flightPlan.destination : target; }

    void finishFlightPoint() { blockedMove = null; }

    boolean turnValid() {
        if (modernTrail == null || modernTrail.turnPoint() == null || lastKnown == null) return false;
        long turn = cellOf(modernTrail.turnPoint());
        double distance = Math.hypot((HunterCell.x(turn) - HunterCell.x(lastKnown)) * 16.0,
            (HunterCell.z(turn) - HunterCell.z(lastKnown)) * 16.0);
        return highways.distance(dimension, turn) - highways.distance(dimension, lastKnown) > 0.5 * distance;
    }

    private static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }

    void endBranch(String reason, boolean confirmed, HunterEndPlace endPlace, TickContext ctx) {
        confirmed = (confirmed || endPlace == HunterEndPlace.LOST) && confirmedTrailEnd();
        boolean hadBranch = segment != null || lastKnown != null;
        HunterGrid grid = runtime.regions().grid();
        HunterMapView view = modernTrail == null ? null : modernTrail.view();
        if (view != null) addModernFrontiers(view);
        Long cap = view == null ? null : view.cap();
        HunterNode portal = endPlace == HunterEndPlace.NONE || cap == null ? null : skipMemory.portalNear(cap);
        EndSpot spot = endSpot(endPlace, cap, portal);
        double endCorridor = era() == ChunkEra.MODERN_STORED ? settings.integer("modern-highway-corridor") : tuning().highwayTolerance();
        boolean nearHighway = spot.cell() != null && !(highways.distance(dimension, spot.cell()) > endCorridor);
        boolean retained = confirmed && spot.cell() != null && !nearHighway && retainEndAt(spot);
        if (confirmed && retained) skipMemory.confirmEnd(spot.cell());
        if (confirmed && segment != null && grid != null) completeSegment(grid);
        if (hadBranch) concludeBranch(reason, confirmed || endPlace != HunterEndPlace.NONE, branchEndKind(endPlace, retained, nearHighway), confirmed);
        runtime.log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason + " end=" + (retained ? spot.reason() : "none")
            + " cap=" + (cap == null ? "none" : HunterCell.x(cap) + "," + HunterCell.z(cap)) + " portal=" + (portal == null ? "none" : portal.id)
            + endDiagnostics(view));
        clearBranch();
        if (hadBranch) ctx.progress("hunter branch finished: " + reason);
    }

    private record EndSpot(Long cell, String reason) {}

    private String endDiagnostics(HunterMapView view) {
        String chosen = view == null || view.chosen() == null ? "none" : Long.toString(Math.round(Math.toDegrees(view.chosen().heading())));
        String probes = view == null ? "" : view.unseenProbes().stream()
            .map(cell -> HunterCell.x(cell) + "," + HunterCell.z(cell) + " knowledge=" + navigation.knowledge(runtime.regions().grid(), dimension, cell)).collect(Collectors.joining("; "));
        return " playerChunk=" + (player.feet().getX() >> 4) + "," + (player.feet().getZ() >> 4)
            + " chosen=" + chosen + " probes=[" + probes + "]";
    }

    private EndSpot endSpot(HunterEndPlace endPlace, Long cap, HunterNode portal) {
        if (endPlace == HunterEndPlace.NONE) return new EndSpot(null, "lastKnown");
        if (portal != null) return new EndSpot(HunterCell.key(portal.chunkX, portal.chunkZ), "portal");
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY && modernTrail != null && modernTrail.approachStart() != null) {
            return new EndSpot(cellOf(modernTrail.approachStart().position()), "approach");
        }
        if (turnValid()) return new EndSpot(cellOf(modernTrail.turnPoint()), "turn");
        if (endPlace == HunterEndPlace.LOST && cap != null) return new EndSpot(cap, "cap");
        return new EndSpot(lastKnown, "lastKnown");
    }

    private boolean retainEndAt(EndSpot spot) {
        boolean late = era() == ChunkEra.MODERN_STORED && modernTrail != null && modernTrail.followed() < settings.integer("modern-end-min-chunks") * 16.0;
        return skipMemory.retainEnd(spot.cell(), era(), segment == null ? List.of() : List.of(segment.id()), late, spot.reason());
    }

    private String branchEndKind(HunterEndPlace endPlace, boolean retained, boolean nearHighway) {
        if (endPlace == HunterEndPlace.STALLED) return HunterBranchLedger.STALLED;
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY || nearHighway) return HunterBranchLedger.HIGHWAY;
        return retained ? HunterBranchLedger.END : HunterBranchLedger.JUNCTION;
    }

    private void completeSegment(HunterGrid grid) {
        grid.traversed.add(segment.id());
        grid.removeFrontier(segment.id() + ":A");
        grid.removeFrontier(segment.id() + ":B");
        long anchor = segment.centerline().get(segment.centerline().size() / 2);
        grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
        runtime.regions().complete(segment);
    }

    private void concludeBranch(String reason, boolean finished, String kind, boolean confirmed) {
        if (finished) branchIds().forEach(id -> choice.settle(id, kind, reason, confirmed));
        else if (failedTooOften()) giveUpBranch(reason);
        else postponeAfterFailure(reason);
    }

    private void postponeAfterFailure(String reason) {
        List<Postponed> branches = postponed(runtime.regions().grid());
        postpone(reason);
        branches.forEach(branch -> choice.noteFailure(branch.id()));
    }

    void settleBranch(String kind) {
        branchIds().forEach(id -> choice.settle(id, kind));
    }

    void postpone(String reason) { postpone(reason, ""); }

    private void postpone(String reason, String detail) {
        HunterGrid grid = runtime.regions().grid();
        if (requeues(grid)) grid.putFrontier(requeuedBand());
        for (Postponed branch : postponed(grid)) choice.park(branch.id(), reason, branch.target(), detail);
    }

    private boolean failedTooOften() {
        return postponed(runtime.regions().grid()).stream()
            .anyMatch(branch -> choice.failures(branch.id()) + 1 >= settings.integer("branch-failure-resumes"));
    }

    private void giveUpBranch(String reason) {
        for (Postponed branch : postponed(runtime.regions().grid())) {
            choice.settle(branch.id(), HunterBranchLedger.UNREACHABLE);
            if (branch.target() != null) search.noteIsland(dimension, branch.id(), branch.target());
            runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + dimension + " failures=" + settings.integer("branch-failure-resumes") + " reason=" + reason);
        }
    }

    private boolean requeues(HunterGrid grid) { return segment == null && lastKnown != null && grid != null; }

    private List<Postponed> postponed(HunterGrid grid) {
        if (requeues(grid)) {
            HunterFrontier requeued = requeuedBand();
            return List.of(new Postponed(requeued.id(), requeued.target()));
        }
        return branchIds().stream().map(id -> new Postponed(id, lastKnown)).toList();
    }

    private record Postponed(String id, Long target) {}

    private List<String> branchIds() {
        List<String> ids = new ArrayList<>();
        if (segment != null) { ids.add(segment.id() + ":A"); ids.add(segment.id() + ":B"); }
        if (branchFrontier != null) ids.add(branchFrontier.id());
        if (ids.isEmpty() && lastKnown != null) ids.add("cell:" + HunterCell.x(lastKnown) + "," + HunterCell.z(lastKnown));
        return ids;
    }

    private HunterFrontier requeuedBand() {
        HunterMapView view = modernTrail == null ? null : modernTrail.view();
        long resume = view != null && view.target() != null ? view.target() : view != null && view.cap() != null ? view.cap() : lastKnown;
        String id = branchFrontier != null ? branchFrontier.id() : "modern:" + HunterCell.x(resume) + "," + HunterCell.z(resume);
        return new HunterFrontier(id, "", "", resume, heading, 1, player.epochMs());
    }

    private static final int UNKNOWN_TRANSIT_BUDGET_TICKS = 1200;

    int transitBudgetTicks() {
        double blocks = frontier == null ? 0 : travelDistance(runtime.regions().grid(), player.x() / 16, player.z() / 16, frontier.target()) * 16;
        int ticks = Double.isFinite(blocks) ? budgetTicks(blocks) : UNKNOWN_TRANSIT_BUDGET_TICKS;
        runtime.log("TRANSIT_BUDGET blocks=" + blocks + " ticks=" + ticks);
        return ticks;
    }

    int approachBudgetTicks() {
        BlockPos point = crossingApproachPoint();
        double blocks = point == null ? 0 : travelDistance(runtime.regions().grid(), player.x() / 16, player.z() / 16,
            HunterCell.key(point.getX() >> 4, point.getZ() >> 4)) * 16;
        int ticks = budgetTicks(blocks);
        runtime.log("APPROACH_BUDGET blocks=" + blocks + " ticks=" + ticks);
        return ticks;
    }

    int budgetTicks(double blocks) {
        long ticks = Math.max(1, (long) Math.ceil(20 * (blocks / settings.decimal("transit-min-speed")
            + settings.integer("transit-margin-seconds"))));
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    private boolean flyingUnderCeiling() { return player.underCeiling(); }

    private HunterGroundBelow.Floor floorBelow(BlockPos feet) { return player.floorBelow(feet); }

    double onwardHeading() {
        if (target == null) return frontierChosen() ? frontier.heading() : heading;
        return paths.onwardHeading(cellOf(target), new HunterGroundPoint(player.x() / 16, player.z() / 16));
    }

    boolean crossingApproachActive() { return approachKey != null; }

    void noteTrailEnd(HunterEndCause cause) {
        endCause = cause;
        if (cause == HunterEndCause.CONTINUES) endSeenSince = NOT_SEEN;
        else if (endSeenSince == NOT_SEEN) endSeenSince = clockTick;
    }

    BlockPos returnToTrail() { return returnToTrail; }

    void clearReturnToTrail() { returnToTrail = null; }

    boolean returnToTrailDue() { return returnToTrail != null; }



    boolean crossingDueNow() {
        String reason = stayAfterUserCrossing ? "user-crossing-arrival" : lineActive() ? "line-active" : !following() && !skipMemory.orderedUserDueNow() ? "not-following"
            : crossingRefused ? "crossing-refused"
            : skip != null ? "skip-selected" : approachKey != null ? "approach-active" : openCrossing() != null && !skipMemory.orderedUserDueNow() ? "open-crossing"
            : skipMemory.crossingPostponed() ? "postponed" : null;
        if (reason != null) {
            skipMemory.noteNotNow(reason);
            return false;
        }
        return skipMemory.nowBest() != null;
    }

    boolean crossingNotSelected() { return skip == null; }

    HunterBranchRequest.Request request() { return HunterBranchRequest.current(runtime.world().server()); }

    boolean requestDue() {
        HunterBranchRequest.Request request = request();
        if (request == null || request.state() != HunterBranchRequest.State.PLACED) return false;
        HunterBranchRequest.Reason busy = busyReason(request.intent());
        boolean occupied = busy != null && busy != HunterBranchRequest.Reason.OTHER_DIMENSION;
        HunterBranchRequest.Reason waiting = occupied ? busy : following() ? null : HunterBranchRequest.Reason.NOT_FOLLOWING;
        request.waiting(waiting);
        return waiting == null;
    }

    boolean requestReached() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED && following();
    }

    private HunterBranchRequest.Request engagedRequest() {
        HunterBranchRequest.Request request = request();
        return request != null && request.state() == HunterBranchRequest.State.ENGAGED ? request : null;
    }

    boolean requestUnservable() {
        HunterBranchRequest.Request request = engagedRequest();
        return request != null && servingRefusal(request) != null;
    }

    private HunterBranchRequest.Reason servingRefusal(HunterBranchRequest.Request request) {
        HunterGrid grid = runtime.regions().grid();
        return grid == null ? HunterBranchRequest.Reason.STALE : choice.requestRefusal(grid, request.intent().branchId());
    }

    void refuseUnservableRequest() {
        HunterBranchRequest.Request request = engagedRequest();
        refuseRequest(request, servingRefusal(request));
    }

    void answerRequest() {
        HunterBranchRequest.Request request = request();
        HunterBranchRequest.Reason refusal = requestRefusal(request.intent());
        if (refusal == null) parkForRequest(request);
        else refuseRequest(request, refusal);
    }

    private HunterBranchRequest.Reason requestRefusal(HunterBranchRequest.Intent intent) {
        HunterBranchRequest.Reason busy = busyReason(intent);
        return busy != null ? busy : branchRefusal(intent);
    }

    private boolean portalBusy() { return skip != null || approachKey != null; }

    boolean trailCell(long cell) { return eraOf(cell).trail(); }

    String orderBusy() {
        HunterBranchRequest.Reason busy = busyReason(dimension);
        return busy == null ? null : busy.name();
    }

    private HunterBranchRequest.Reason busyReason(HunterBranchRequest.Intent intent) { return busyReason(intent.dimension()); }

    private HunterBranchRequest.Reason busyReason(HunterDimension target) {
        if (target != dimension) return HunterBranchRequest.Reason.OTHER_DIMENSION;
        if (portalBusy()) return HunterBranchRequest.Reason.PORTAL_BUSY;
        if (search.active()) return HunterBranchRequest.Reason.SEARCH_ACTIVE;
        return regear.needed() ? HunterBranchRequest.Reason.REGEAR_DUE : null;
    }

    private HunterBranchRequest.Reason branchRefusal(HunterBranchRequest.Intent intent) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null || !intent.branchId().equals(grid.trailMap.owner(intent.accessCell()))) return HunterBranchRequest.Reason.STALE;
        if (intent.branchId().equals(grid.trailMap.engaged())) return HunterBranchRequest.Reason.ALREADY_FOLLOWED;
        return choice.requestRefusal(grid, intent.branchId());
    }

    boolean requestParked() { return !ledger.parkedFor(dimension, HunterBranchLedger.REQUESTED).isEmpty(); }

    boolean resumeFollowing() {
        ledger.release(dimension, HunterBranchLedger.REQUESTED);
        runtime.log("REQUEST_RESUMED case=" + applyBranch() + " following=" + following());
        return following();
    }

    void refuseRequest(HunterBranchRequest.Request request, HunterBranchRequest.Reason reason) {
        boolean engaged = request.state() == HunterBranchRequest.State.ENGAGED;
        request.refuse(reason);
        if (engaged) resumeFollowing();
        runtime.log("REQUEST_REFUSED branch=" + request.intent().branchId() + " reason=" + reason);
    }

    private void parkForRequest(HunterBranchRequest.Request request) {
        request.engage();
        runtime.log("REQUEST_ENGAGED branch=" + request.intent().branchId());
        branches.put(dimension, branchState());
        postpone(HunterBranchLedger.REQUESTED, " request=" + request.intent().branchId());
        clearBranch();
    }

    void finishRequest() {
        HunterBranchRequest.Request request = request();
        request.finish();
        runtime.log("REQUEST_DONE branch=" + request.intent().branchId() + " engaged=" + runtime.regions().grid().trailMap.engaged());
    }

    void parkForCrossing(HunterNode node) {
        postpone(HunterBranchLedger.CROSSING_NOW, " node=" + node.id);
        clearBranch();
    }

    void noteCarrotTime(long nanos) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return;
        grid.measurements.carrot(nanos);
        String slow = grid.measurements.slowTick(nanos, System.currentTimeMillis());
        if (slow != null) runtime.log(slow);
    }

    void noteTiming(java.util.function.ObjLongConsumer<HunterMeasurements> note, long value) {
        HunterGrid grid = runtime.regions().grid();
        if (grid != null) note.accept(grid.measurements, value);
    }

    boolean flyingAlongTrail() {
        return !(modernTrail != null && modernTrail.returning()) && stopPoint == null && returnToTrail == null && following();
    }

    double trailFlightDistance() {
        return settings.decimal(modernTrail != null && following() ? "modern-path-distance" : "native-path-distance");
    }

    int cruiseY(List<HunterGroundPoint> path, int feetY) {
        return dimension == HunterDimension.OVERWORLD ? settings.integer("overworld-cruise-y") : new HunterCruiseAltitude(world).choose(path, feetY);
    }

    String failure(TickContext ctx) { return ctx.bb().get(ctx.owner(), FAILURE).orElse("UNKNOWN: no recorded failure"); }

    void observeVisibleTrail(TickContext ctx) {
        if (modernTrail == null || !following()) return;
        int radius = player.viewDistance();
        modernTrail.route(this);
        if (modernTrail.observe(ctx, runtime.regions().grid(), dimension, navigation, radius, tuning())) {
            crossingState.observe(modernTrail.view().branches(), clockTick);
            noteUnseenAhead(modernTrail.view());
            if (ctx.tick() - viewLoggedAt >= VIEW_LOG_TICKS) {
                viewLoggedAt = ctx.tick();
                runtime.trace(HunterViewTrace.format(modernTrail.view(), modernTrail.steadyHeading(), modernTrail.approach(), modernTrail.followed()));
            }
            addModernFrontiers(modernTrail.view());
        }
    }

    private static final int UNSEEN_LOG_TICKS = 20;
    private static final int VIEW_LOG_TICKS = 20;
    private long unseenLoggedAt = -UNSEEN_LOG_TICKS;
    private long viewLoggedAt = -VIEW_LOG_TICKS;

    private void noteUnseenAhead(HunterMapView view) {
        if ((!view.unseenAhead() && !modernTrail.unseenProbesUnloaded(world)) || clockTick - unseenLoggedAt < UNSEEN_LOG_TICKS) return;
        unseenLoggedAt = clockTick;
        String cells = view.unseenProbes().stream().map(cell -> {
            BlockPos point = navigation.point(cell, player.feet().getY());
            return HunterCell.x(cell) + "," + HunterCell.z(cell) + " loaded=" + player.loaded(point) + " knowledge=" + navigation.knowledge(runtime.regions().grid(), dimension, cell);
        }).collect(java.util.stream.Collectors.joining("; "));
        runtime.log("UNSEEN_AHEAD from=" + view.probeOrigin() + " cells=[" + cells + "]");
    }

    void addModernFrontiers(HunterMapView view) {
        choice.forgetSavedFrontier();
    }

    String operationPosition() {
        HunterGrid grid = runtime.regions().grid();
        return " branch=" + (grid == null ? "none" : grid.trailMap.engaged()) + " cursor=" + (grid == null ? 0 : grid.trailMap.cursor());
    }

    HunterTrailExclusions trailExclusions() {
        return new HunterTrailExclusions(dimension, settings.integer("modern-highway-corridor"), settings.decimal("highway-relevance-blocks"), this::userPortalCell);
    }

    boolean userPortalCell(long cell) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return false;
        int x = HunterCell.x(cell);
        int z = HunterCell.z(cell);
        return grid.portalIndex.query(x, z, x, z).stream()
            .filter(portal -> (int) Math.floor(portal.x() / 16) == x && (int) Math.floor(portal.z() / 16) == z)
            .anyMatch(portal -> userPortals.isUser(dimension, portal));
    }

    int escapeBudgetTicks() {
        if (modernTrail == null || modernTrail.approachStart() == null) return settings.integer("transition-seconds") * 20;
        BlockPos start = modernTrail.approachStart().position();
        double distance = Math.hypot(start.getX() - player.feet().getX(), start.getZ() - player.feet().getZ());
        long ticks = Math.max(1, (long) Math.ceil(20 * (distance / settings.decimal("transit-min-speed")
            + settings.integer("transit-margin-seconds"))));
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    void markStopInspected(TickContext ctx, boolean completed) {
        HunterNode point = stopPoint;
        if (point == null) return;
        point.inspected = true;
        stopPoint = null;
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) throw new IllegalStateException("stop point memory unavailable");
        HunterNode current = grid.nodes.get(point.id);
        if (current != null) current.inspected = true;
        grid.touch(point.chunkX, point.chunkZ);
        runtime.regions().save(point.dimension, HunterRegion.key(point.chunkX, point.chunkZ)).exceptionally(ex -> {
            runtime.log("STOP_INSPECTION_SAVE_FAILED node=" + point.id + " reason=" + ex.getMessage());
            return null;
        });
        if (completed) ctx.progress("hunter stop inspected=" + point.id);
    }

    void noteFailure(TickContext ctx, String label) {
        String failure = failure(ctx);
        int colon = failure.indexOf(": ");
        String code = colon < 0 ? "UNKNOWN" : failure.substring(0, colon);
        String reason = colon < 0 ? failure : failure.substring(colon + 2);
        runtime.log("STAGE_FAILED stage=" + label + " code=" + code + " reason=" + reason);
    }

    boolean branchPresent() { return segment != null || lastKnown != null; }

    String branchLabel() { return segment != null ? segment.id() : lastKnown != null ? "last-known" : "none"; }

    String courseEndOffset() { return course.empty() ? "none" : (HunterCell.x(course.end()) - x()) + "," + (HunterCell.z(course.end()) - z()); }

    boolean followerStalled() {
        return nativeMode() && pilot.stalledTicks() >= settings.integer("stalled-wait-ticks");
    }

    void resetTrailProgress() {
        trailStartX = Double.NaN;
        trailStartZ = Double.NaN;
        trailMaximum = 0;
        trailProven = 0;
        trailGainAt = -1;
        trailObservedAt = -1;
    }

    void noteTrailProgress(TickContext ctx) {
        if (lastKnown == null || frontierChosen()) return;
        if (trailGainAt < 0 || trailObservedAt >= 0 && ctx.tick() - trailObservedAt > 40) trailGainAt = ctx.tick();
        trailObservedAt = ctx.tick();
        double gained = modernTrail == null ? 0 : modernTrail.gain(ctx.tick());
        if (gained <= 0) return;
        trailMaximum += gained / 16;
        if (trailMaximum - trailProven < 1) return;
        trailProven = trailMaximum;
        trailGainAt = ctx.tick();
        ctx.progress("hunter trail advance=" + trailMaximum + " chunks");
    }
}
