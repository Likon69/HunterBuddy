package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.BaritoneBridge;
import com.hunterbuddy.behavior.mc.BlackboardEquipmentJournal;
import com.hunterbuddy.behavior.mc.EquipmentJournal;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.mc.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.util.GliderSwap;
import com.hunterbuddy.util.Rockets;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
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
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.BlockPos;

public final class HunterRoute {
    public static final Key<String> FAILURE = new Key<>("hunter-route-failure", String.class, Scope.OWNER, false);
    private static final long WAITING_TICKS = 40;
    private static final long TRAIL_PROGRESS_TICKS = 60 * 20L;
    private static final int NEAREST_TRAIL_REACH = 64;
    private static final long TRAIL_COUNT_TICKS = 40;
    private static final int TRAIL_COUNT_ENTRIES = 256;
    private static final double SAMPLE_STEP = 16;
    private static final double OFF_TRAIL_LOG_BLOCKS = 100;
    private static final long OFF_TRAIL_LOG_TICKS = 20;
    final HunterRouteRuntime runtime;
    final HunterSettings settings;
    final WorldReader world;
    final HunterPlayerView player;
    final BaritoneBridge baritone;
    final Outputs outputs;
    final EquipmentJournal journal = new BlackboardEquipmentJournal("hunter", null);
    final HunterNavigation navigation;
    final HunterKnownPaths paths;
    final HunterHighways highways = new HunterHighways();
    private final boolean paletteChunksEnabled;
    private Double startingHeading;
    HunterModernTrail modernTrail;
    final Deque<Long> eraAnchors = new ArrayDeque<>();
    Long anchorReturn;
    private HunterDimension dimension;
    private final Map<HunterDimension, HunterBranchState> branches = new EnumMap<>(HunterDimension.class);
    final HunterPassage passage;
    final HunterFlightDistance flightDistance = new HunterFlightDistance();
    final HunterRegear regear;
    final Map<String, Integer> attempts = new HashMap<>();
    final HunterBranchLedger ledger = new HunterBranchLedger();
    final HunterOwnPortals ownPortals = new HunterOwnPortals(this);
    private final HunterPassageZones passageZones = new HunterPassageZones();
    HunterFrontier branchFrontier;
    boolean resuming;
    private final Map<Long, long[]> trailCellCounts = new HashMap<>();
    private long offTrailLoggedAt = Long.MIN_VALUE;
    final Set<String> failedPortals = new HashSet<>();
    final Map<Long, Integer> approachFailures = new HashMap<>();
    Long approachKey;
    private HunterNode approachNode;
    private HunterCrossing approachCrossing;
    private BlockPos approachPoint;
    long clockTick;
    boolean fieldPending;
    private final Set<String> unknownFrontiers = new HashSet<>();
    private final Set<String> visitedFrontiers = new HashSet<>();
    final List<HunterNode> skips = new ArrayList<>();
    final List<HunterCrossing> crossings = new ArrayList<>();
    final HunterSkipMemory skipMemory = new HunterSkipMemory(this);
    String endCandidate = "";
    boolean arrival;
    HunterCheckContext skip;
    boolean crossingRefused;
    String crossingRefusal;
    boolean regearRequested;
    boolean acquired;
    boolean nothingToAcquire;
    boolean stateRestored;
    HunterRouteEnd end;
    HunterFoundSite found;
    HunterNode stopPoint;
    HunterSegment segment;
    HunterFrontier next;
    HunterFrontier frontier;
    boolean frontierExhausted;
    boolean legRefused;
    BlockPos target;
    Long lastKnown;
    double heading;
    String result = "no private old trail available";
    String flightFailure;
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
    CompletableFuture<HunterFrontier> saved;
    private HunterTuning measuredTuning;
    private HunterGrid followsGrid;
    private HunterDimension followsDimension;
    private double followsTolerance;
    private double followsRatio;
    private final Map<String, SegmentFollow> segmentFollows = new HashMap<>();
    private long savedReadAt = Long.MIN_VALUE;

    public HunterRoute(HunterRouteRuntime runtime, HunterSettings settings, WorldReader world, BaritoneBridge baritone, Outputs outputs, HunterPassage passage, HunterPlayerView player, HunterNavigation navigation) {
        this.runtime = runtime;
        this.settings = settings;
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        this.passage = passage;
        this.player = Objects.requireNonNull(player);
        this.navigation = Objects.requireNonNull(navigation);
        paths = new HunterKnownPaths(navigation, () -> tuning().highwayTolerance(), player::viewDistance,
            () -> settings.integer("analysis-ticks"), this::clockTick, runtime::log);
        startingHeading = !player.present() ? null : Math.toRadians(player.yaw() + 90);
        heading = startingHeading == null ? 0 : startingHeading;
        paletteChunksEnabled = player.paletteChunksEnabled();
        regear = new HunterRegear(this);
        switchDimension(HunterDimension.from(player.dimensionKey()));
    }

    HunterDimension dimension() { return dimension; }
    long clockTick() { return clockTick; }
    boolean paletteChunksDisabled() { return !paletteChunksEnabled; }
    boolean netherRoofUnsupported() { return !stateRestored && nativeMode() && !baritone.elytraAvailable(); }
    boolean glidingWithoutChestplate() { return !stateRestored && world.client().player.isGliding() && noChestplate(); }
    boolean endReached() { return end != null; }
    boolean foundEnd() { return end != null && end.kind() == HunterRouteEnd.Kind.FOUND; }
    boolean endActionDisconnect() { return settings.endAction() == HunterEndAction.DISCONNECT; }
    boolean skipSelected() { return skip != null; }
    boolean portalCandidateDue() { return noCurrentBranch() && skipMemory.best() != null; }
    boolean lateEndDue() { return !crossingRefused && noCurrentBranch() && skipMemory.best() == null && frontierExhausted && skipMemory.lateBest() != null; }
    boolean returnCrossingDue() { return !crossingRefused && noCurrentBranch() && skipMemory.best() == null && frontierExhausted && openCrossing() != null; }
    boolean crossingApproachDue() {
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
        if (!noCurrentBranch()) return null;
        if (approachKey != null) return lockedApproachPoint();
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
            travelWaypoint(approachKey, "CROSSING_PATH x=" + approachPoint.getX() + " z=" + approachPoint.getZ(), true);
        }
        return approachPoint;
    }

    boolean knownFieldPending() {
        if (!noCurrentBranch() || approachKey != null) return false;
        fieldPending = false;
        HunterNode node = skipMemory.best();
        if (fieldPending || node != null && Double.isNaN(nodeDistance(node))) return true;
        if (node != null) return false;
        if (!crossingRefused && frontierExhausted) {
            fieldPending = false;
            node = skipMemory.lateBest();
            if (fieldPending || node != null && Double.isNaN(nodeDistance(node))) return true;
            if (node != null) return false;
        }
        fieldPending = false;
        best();
        if (!fieldPending && !crossingRefused && frontierExhausted) ownPortals.nearestUnused();
        return fieldPending;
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
    boolean trailNotRestored() { return !acquired; }
    boolean trailAcquired() { return acquired; }
    boolean noTrailYet() { return true; }
    double acquisitionHeading() { return startingHeading == null ? heading : startingHeading; }
    void markAcquired() { acquired = true; startingHeading = null; arrival = false; }
    boolean memoryLoaded() { return runtime.regions().memory() != null; }
    boolean acquisitionExpired() { return acquireFailure != null && acquireFailure.startsWith("TIMEOUT"); }
    boolean nativeMode() { return HunterTravelTree.nativeMode(this); }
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
    boolean noFreeInventorySlot() { return new InventoryLayout(world).freeSlot() < 0; }
    boolean flightResourcesExhausted() { return flightReserveReached() || noChestplate(); }
    boolean publicLegRefused() { return legRefused; }
    boolean trailMemoryMissing() { return runtime.regions().grid() == null && following(); }
    boolean traceLost() {
        return following() && trailGainAt >= 0 && routeTick - trailGainAt >= TRAIL_PROGRESS_TICKS;
    }
    boolean modernLost() {
        return modernTrail != null && following() && (modernTrail.view() == null ? modernTrail.arrival() : modernTrail.view().lost())
            && !modernTrail.onlyTowardHighway();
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
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return false;
        stopPoint = grid.nodes.values().stream().filter(node -> node.kind == HunterNode.Kind.STOP && !node.inspected && node.dimension == dimension)
            .filter(node -> distance(HunterCell.key(node.chunkX, node.chunkZ)) < settings.integer("stop-approach"))
            .min(Comparator.comparingDouble(node -> distance(HunterCell.key(node.chunkX, node.chunkZ)))).orElse(null);
        return stopPoint != null;
    }
    boolean otherDimensionBranchesOpen() { return !crossingRefused && noCurrentBranch() && frontierExhausted && ownPortals.nearestUnused() != null; }
    boolean frontiersExhausted() { return noCurrentBranch() && frontierExhausted; }
    boolean noBranch() { return true; }
    private boolean noCurrentBranch() { return lastKnown == null && !frontierChosen(); }

    void refresh(long tick) {
        routeTick = tick;
        measuredTuning = settings.tuning();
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
        if (previous != null) branches.put(previous, branchState());
        clearBranch();
        acquired = false;
        frontierExhausted = false;
        unknownFrontiers.clear();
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
        if (dimension != null) snapshot.put(dimension, branchState());
        return new HunterPilotState(1, attempts, ledger.deferrals(clockTick), snapshot, runtime.found().reported(), skips.stream().map(HunterSkip::at).toList(), crossings, false, endCandidate, ledger.ends());
    }

    void restore(HunterPilotState state) {
        runtime.found().restore(state.reportedSites());
        attempts.clear();
        attempts.putAll(state.attempts());
        ledger.restore(state.deferrals(), state.ends(), clockTick);
        branches.clear();
        branches.putAll(state.branches());
        skips.clear();
        state.skips().stream().map(HunterSkip::node).forEach(skips::add);
        crossings.clear();
        crossings.addAll(state.crossings());
        endCandidate = state.endCandidate();
        arrival = false;
        clearBranch();
        acquired = false;
        frontierExhausted = false;
        String restored = applyBranch();
        stateRestored = true;
        logRestored(restored);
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
            if (segment != null && segment.era() != ChunkEra.OLD_112) segment = null;
        }
        if (lastKnown == null && frontier == null) {
            clearBranch();
            acquired = false;
            return "ACQUIRE";
        }
        if (lastKnown != null && !resumed && distance(lastKnown) > vd() + 2) {
            anchorReturn = lastKnown;
            return "RETURN";
        }
        return "CONTINUE";
    }

    private void logRestored(String restored) {
        HunterBranchState branch = branches.get(dimension);
        Long at = branch == null ? null : branch.at();
        runtime.log("PILOT_STATE_RESTORED dimension=" + dimension + " case=" + restored + " stage=" + stage() + " lastKnown=" + lastKnown
            + " at=" + (at == null ? "null" : Math.round(distance(at))));
    }

    void clearBranch() {
        stopPoint = null;
        branchFrontier = null;
        resuming = false;
        segment = null;
        modernTrail = null;
        eraAnchors.clear();
        anchorReturn = null;
        lastKnown = null;
        frontier = null;
        saved = null;
        next = null;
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
        unknownFrontiers.clear();
        heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(this::distance)).orElseThrow();
        modernTrail = new HunterModernTrail(settings, heading, arrival);
        eraAnchors.clear();
        eraAnchors.addLast(lastKnown);
        resetTrailProgress();
        frontierExhausted = false;
        runtime.log("FOLLOW segment=" + segment.id() + " heading=" + heading + " vd=" + vd());
    }

    void selectBand(long center, double direction) {
        segment = null;
        unknownFrontiers.clear();
        heading = direction;
        lastKnown = center;
        modernTrail = new HunterModernTrail(settings, direction, arrival);
        eraAnchors.clear();
        eraAnchors.addLast(lastKnown);
        resetTrailProgress();
        frontierExhausted = false;
        runtime.log("ACQUIRE_BAND era=" + era() + " center=" + HunterCell.x(center) + "," + HunterCell.z(center)
            + " heading=" + Math.toDegrees(heading));
    }

    void aim(long key, TickContext ctx) {
        aim(navigation.point(key, player.feet().getY()), ctx);
    }

    void aim(BlockPos destination, TickContext ctx) {
        HunterGrid grid = runtime.regions().grid();
        if (!navigation.allowed(grid, dimension, destination.getX() >> 4, destination.getZ() >> 4)) {
            refuseOffTrail(grid, destination);
            return;
        }
        if (navigation.publicLeg(dimension, player.feet(), destination, tuning())) {
            result = "public highway leg refused";
            legRefused = true;
            target = null;
            runtime.log("PUBLIC_LEG_REFUSED target=" + destination.toShortString());
            return;
        }
        target = destination;
        ctx.bb().set(ctx.owner(), TickContext.CURRENT_TARGET, "hunter " + stage() + " " + target.toShortString());
    }

    private void refuseOffTrail(HunterGrid grid, BlockPos destination) {
        result = "off-trail target refused";
        legRefused = true;
        target = null;
        runtime.log("OFF_TRAIL_REFUSED target=" + destination.toShortString() + " nearestTrail="
            + navigation.trailDistance(grid, dimension, destination.getX() >> 4, destination.getZ() >> 4, NEAREST_TRAIL_REACH));
    }

    HunterFrontier best() { return resuming ? bestResumable() : bestFresh(); }

    HunterFrontier bestFresh() { return bestAmong(this::openOrWoken, branch -> 0); }

    HunterFrontier bestResumable() { return bestAmong(branch -> true, branch -> attempts.getOrDefault(branch.id(), 0)); }

    private boolean openOrWoken(HunterFrontier branch) {
        return !ledger.parked(branch.id()) || ledger.woken(branch.id(), this::trailCellsNear);
    }

    private HunterFrontier bestAmong(Predicate<HunterFrontier> eligible, ToIntFunction<HunterFrontier> attemptsOf) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<FrontierCandidate> candidates = candidates(grid, eligible);
        FrontierChoice choice = new FrontierChoice();
        for (FrontierCandidate candidate : candidates) {
            int attemptsMade = attemptsOf.applyAsInt(candidate.branch());
            if (choice.pruned(candidate.bound(), attemptsMade)) break;
            double length = travelDistance(grid, player.x() / 16, player.z() / 16, candidate.branch().target(), cells);
            if (!knownFrontierPath(grid, candidate.branch(), length)) continue;
            choice.offer(candidate, attemptsMade, candidate.branch().priority() / (1 + length));
        }
        return choice.branch;
    }

    private List<FrontierCandidate> candidates(HunterGrid grid, Predicate<HunterFrontier> eligible) {
        int radius = paths.radius();
        List<FrontierCandidate> candidates = new ArrayList<>();
        int rank = 0;
        for (HunterFrontier branch : grid.frontier.values()) {
            int originalRank = rank++;
            if (!eligible.test(branch) || settledByRule(grid, branch)) continue;
            double lower = Math.max(0, distance(branch.target()) - radius - 1);
            double bound = branch.priority() > 0 ? branch.priority() / (1 + lower) : Double.POSITIVE_INFINITY;
            candidates.add(new FrontierCandidate(branch, bound, originalRank));
        }
        candidates.sort(Comparator.comparingDouble(FrontierCandidate::bound).reversed().thenComparingInt(FrontierCandidate::rank));
        return candidates;
    }

    private boolean settledByRule(HunterGrid grid, HunterFrontier branch) {
        String id = branch.id();
        if (ledger.ended(dimension, id)) return true;
        if (visitedBand(grid, branch)) return settle(id, HunterBranchLedger.JUNCTION);
        if (!(highways.distance(dimension, branch.target()) > tuning().highwayTolerance())) return settle(id, HunterBranchLedger.HIGHWAY);
        HunterSegment candidate = grid.segments.get(branch.segment());
        if (candidate == null) return false;
        if (grid.traversed.contains(candidate.id())) return settle(id, HunterBranchLedger.JUNCTION);
        return follows(grid, candidate) && settle(id, HunterBranchLedger.HIGHWAY);
    }

    private boolean visitedBand(HunterGrid grid, HunterFrontier branch) {
        return branch.segment().isEmpty() && !ledger.parked(branch.id())
            && HunterExploration.visitedWithin(grid, branch.target(), settings.integer("modern-visited-chunks"));
    }

    boolean settle(String id, String kind) {
        if (ledger.finish(dimension, id, kind)) runtime.log("BRANCH_END id=" + id + " dim=" + dimension + " kind=" + kind);
        return true;
    }

    void park(String id, String reason, Long branchTarget) {
        ledger.park(dimension, id, reason, clockTick, branchTarget, branchTarget == null ? 0 : countTrail(branchTarget));
        runtime.log("BRANCH_PARKED id=" + id + " dim=" + dimension + " reason=" + reason + " resumes=" + ledger.resumes(id));
    }

    int selectNext() {
        int count = attempts.merge(next.id(), 1, Integer::sum);
        if (ledger.parked(next.id())) {
            ledger.resume(next.id());
            runtime.log("BRANCH_RESUMED id=" + next.id() + " dim=" + dimension + " reason=" + ledger.reason(next.id()) + " resumes=" + ledger.resumes(next.id()));
        }
        resuming = false;
        return count;
    }

    int approachFailures(HunterNode node) { return approachFailures.getOrDefault(HunterCell.key(node.chunkX, node.chunkZ), 0); }

    private int countTrail(long center) {
        HunterGrid grid = runtime.regions().grid();
        int radius = vd();
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (navigation.era(grid, dimension, HunterCell.x(center) + dx, HunterCell.z(center) + dz).trail()) count++;
        }
        return count;
    }

    private int trailCellsNear(long center) {
        long[] known = trailCellCounts.get(center);
        if (known != null && clockTick - known[0] < TRAIL_COUNT_TICKS) return (int) known[1];
        if (trailCellCounts.size() > TRAIL_COUNT_ENTRIES) trailCellCounts.clear();
        int count = countTrail(center);
        trailCellCounts.put(center, new long[]{clockTick, count});
        return count;
    }

    private static final class FrontierChoice {
        private HunterFrontier branch;
        private double score = Double.NEGATIVE_INFINITY;
        private int rank = Integer.MAX_VALUE;
        private int attemptsMade = Integer.MAX_VALUE;

        boolean pruned(double bound, int candidateAttempts) {
            return branch != null && bound < score && candidateAttempts >= attemptsMade;
        }

        void offer(FrontierCandidate candidate, int candidateAttempts, double candidateScore) {
            int order = Integer.compare(attemptsMade, candidateAttempts);
            if (order == 0) order = Double.compare(candidateScore, score);
            boolean better = branch == null || order > 0 || order == 0 && candidate.rank() < rank;
            if (!better) return;
            branch = candidate.branch();
            score = candidateScore;
            rank = candidate.rank();
            attemptsMade = candidateAttempts;
        }
    }

    private record SegmentFollow(HunterSegment segment, boolean follows) {}

    private record FrontierCandidate(HunterFrontier branch, double bound, int rank) {}

    private boolean follows(HunterGrid grid, HunterSegment candidate) {
        HunterTuning tuning = tuning();
        if (followsGrid != grid || followsDimension != dimension
            || followsTolerance != tuning.highwayTolerance() || followsRatio != tuning.highwayFollowRatio()) {
            segmentFollows.clear();
            followsGrid = grid;
            followsDimension = dimension;
            followsTolerance = tuning.highwayTolerance();
            followsRatio = tuning.highwayFollowRatio();
        }
        SegmentFollow known = segmentFollows.get(candidate.id());
        if (known == null || known.segment() != candidate) {
            known = new SegmentFollow(candidate, highways.follows(dimension, candidate, tuning));
            segmentFollows.put(candidate.id(), known);
        }
        return known.follows();
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch) {
        return knownFrontierPath(grid, branch, travelDistance(grid, player.x() / 16, player.z() / 16, branch.target()));
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch, double length) {
        if (Double.isNaN(length)) { fieldPending = true; return false; }
        if (Double.isFinite(length)) return true;
        if (paths.complete()) settleUnreachable(branch);
        if (unknownFrontiers.add(branch.id())) runtime.log("FRONTIER_SKIPPED_UNKNOWN_PATH id=" + branch.id() + " distance=" + distance(branch.target())
            + " reason=" + unreachableReason(branch.target()));
        return false;
    }

    private void settleUnreachable(HunterFrontier branch) {
        if (!ledger.parked(branch.id())) {
            park(branch.id(), "no allowed path", branch.target());
            return;
        }
        settle(branch.id(), HunterBranchLedger.UNREACHABLE);
        runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + dimension + " resumes=" + ledger.resumes(branch.id()));
    }

    double travelDistance(HunterGrid grid, double x, double z, long key) {
        if (paths.straight(grid, dimension, x, z, key)) return distance(key);
        return paths.fieldLength(grid, dimension, x, z, key);
    }

    double travelDistance(HunterGrid grid, double x, double z, long key, Long2ByteMap cells) {
        if (paths.straight(grid, dimension, x, z, key, cells)) return distance(key);
        return paths.fieldLength(grid, dimension, x, z, key);
    }

    String unreachableReason(long key) { return paths.blocked(); }

    Long travelWaypoint(long key, String label, boolean choose) {
        if (choose) paths.forget();
        HunterGrid grid = runtime.regions().grid();
        double x = player.x() / 16;
        double z = player.z() / 16;
        HunterKnownPaths.Travel previous = paths.current();
        HunterKnownPaths.Travel travel = paths.travel(grid, dimension, x, z, key);
        if (travel == null) {
            if (Double.isNaN(travelDistance(grid, x, z, key))) return null;
            runtime.log("TRAVEL_UNREACHABLE key=" + HunterCell.x(key) + "," + HunterCell.z(key));
            return key;
        }
        if (travel != previous) runtime.log(label + " length=" + Math.round(travel.length * 10) / 10.0 + " straight=" + travel.straight
            + " waypoints=" + travel.segments + " highway=" + Math.round(paths.highwayClearance(travel)));
        return paths.waypoint(grid, x, z, player.feet(), tuning());
    }

    boolean frontierReady() {
        fieldPending = false;
        next = best();
        if (fieldPending) { next = null; return false; }
        if (next != null) return true;
        if (saved == null) return requestSavedFrontier();
        if (!saved.isDone()) return false;
        try { next = saved.join(); }
        catch (RuntimeException ex) {
            runtime.log("FRONTIER_READ_FAILED reason=" + ex.getMessage());
            saved = null;
            throw ex;
        }
        if (next == null && !resuming) return startResuming();
        if (next == null) return true;
        return savedFrontierUsable();
    }

    private boolean requestSavedFrontier() {
        long now = player.nowMs();
        if (savedReadAt != Long.MIN_VALUE && now - savedReadAt < settings.integer("frontier-read-seconds") * 1000L) return false;
        saved = runtime.regions().savedFrontier(player.feet().getX(), player.feet().getZ(), excludedFrontiers());
        savedReadAt = now;
        return false;
    }

    private boolean startResuming() {
        resuming = true;
        saved = null;
        savedReadAt = Long.MIN_VALUE;
        return false;
    }

    private Set<String> excludedFrontiers() {
        HunterGrid grid = runtime.regions().grid();
        Set<String> excluded = new HashSet<>(ledger.endedIds(dimension));
        if (!resuming) ledger.parkedIds().stream().filter(id -> !ledger.woken(id, this::trailCellsNear)).forEach(excluded::add);
        excluded.addAll(unknownFrontiers);
        excluded.addAll(visitedFrontiers);
        if (grid == null) return excluded;
        for (String id : grid.traversed) { excluded.add(id + ":A"); excluded.add(id + ":B"); }
        grid.frontier.values().stream().filter(branch -> visitedBand(grid, branch)).forEach(branch -> excluded.add(branch.id()));
        return excluded;
    }

    private boolean savedFrontierUsable() {
        HunterGrid grid = runtime.regions().grid();
        if (grid != null && visitedBand(grid, next)) {
            if (visitedFrontiers.add(next.id())) runtime.log("FRONTIER_SKIPPED_VISITED id=" + next.id() + " distance=" + distance(next.target()));
            return forgetSavedFrontier();
        }
        if (knownFrontierPath(grid, next)) return true;
        return fieldPending ? discardPendingFrontier() : forgetSavedFrontier();
    }

    private boolean discardPendingFrontier() {
        next = null;
        return false;
    }

    private boolean forgetSavedFrontier() {
        next = null;
        saved = null;
        savedReadAt = Long.MIN_VALUE;
        return false;
    }

    void retryFrontierRead() {
        if (saved != null && saved.isDone() && player.nowMs() - savedReadAt
            >= settings.integer("frontier-read-seconds") * 1000L) saved = null;
    }

    boolean turnValid() {
        if (modernTrail == null || modernTrail.turnPoint() == null || lastKnown == null) return false;
        long turn = cellOf(modernTrail.turnPoint());
        double distance = Math.hypot((HunterCell.x(turn) - HunterCell.x(lastKnown)) * 16.0,
            (HunterCell.z(turn) - HunterCell.z(lastKnown)) * 16.0);
        return highways.distance(dimension, turn) - highways.distance(dimension, lastKnown) > 0.5 * distance;
    }

    private static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }

    void endBranch(String reason, boolean confirmed, HunterEndPlace endPlace, TickContext ctx) {
        boolean hadBranch = segment != null || lastKnown != null;
        HunterGrid grid = runtime.regions().grid();
        HunterVisibleTrail view = modernTrail == null ? null : modernTrail.view();
        Long cap = view == null ? null : view.cap();
        HunterNode portal = endPlace == HunterEndPlace.NONE || cap == null ? null : skipMemory.portalNear(cap);
        EndSpot spot = endSpot(endPlace, cap, portal);
        double endCorridor = era() == ChunkEra.MODERN_STORED ? settings.integer("modern-highway-corridor") : tuning().highwayTolerance();
        boolean nearHighway = spot.cell() != null && !(highways.distance(dimension, spot.cell()) > endCorridor);
        boolean retained = spot.cell() != null && !nearHighway && retainEndAt(spot);
        if (confirmed && segment != null && grid != null) completeSegment(grid);
        if (hadBranch) concludeBranch(reason, confirmed || endPlace != HunterEndPlace.NONE, branchEndKind(endPlace, retained, nearHighway));
        runtime.log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason + " end=" + (retained ? spot.reason() : "none")
            + " cap=" + (cap == null ? "none" : HunterCell.x(cap) + "," + HunterCell.z(cap)) + " portal=" + (portal == null ? "none" : portal.id));
        clearBranch();
        if (hadBranch) ctx.progress("hunter branch finished: " + reason);
    }

    private record EndSpot(Long cell, String reason) {}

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

    private void concludeBranch(String reason, boolean finished, String kind) {
        if (finished) settleBranch(kind);
        else postpone(reason);
    }

    void settleBranch(String kind) {
        branchIds().forEach(id -> settle(id, kind));
    }

    void postpone(String reason) {
        HunterGrid grid = runtime.regions().grid();
        if (segment == null && lastKnown != null && grid != null) {
            HunterFrontier requeued = requeuedBand();
            grid.putFrontier(requeued);
            park(requeued.id(), reason, requeued.target());
            return;
        }
        for (String id : branchIds()) park(id, reason, lastKnown);
    }

    private List<String> branchIds() {
        List<String> ids = new ArrayList<>();
        if (segment != null) { ids.add(segment.id() + ":A"); ids.add(segment.id() + ":B"); }
        if (branchFrontier != null) ids.add(branchFrontier.id());
        if (ids.isEmpty() && lastKnown != null) ids.add("cell:" + HunterCell.x(lastKnown) + "," + HunterCell.z(lastKnown));
        return ids;
    }

    private HunterFrontier requeuedBand() {
        HunterVisibleTrail view = modernTrail == null ? null : modernTrail.view();
        long resume = view != null && view.target() != null ? view.target() : view != null && view.cap() != null ? view.cap() : lastKnown;
        String id = branchFrontier != null ? branchFrontier.id() : "modern:" + HunterCell.x(resume) + "," + HunterCell.z(resume);
        return new HunterFrontier(id, "", "", resume, heading, 1, player.epochMs());
    }

    int transitBudgetTicks() {
        double blocks = frontier == null ? 0 : travelDistance(runtime.regions().grid(), player.x() / 16, player.z() / 16, frontier.target()) * 16;
        int ticks = budgetTicks(blocks);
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

    private int budgetTicks(double blocks) {
        long ticks = Math.max(1, (long) Math.ceil(20 * (blocks / settings.decimal("transit-min-speed")
            + settings.integer("transit-margin-seconds"))));
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    BlockPos projectedTarget(FlightPlan plan) {
        boolean alongTrail = !(modernTrail != null && modernTrail.returning())
            && stopPoint == null && following();
        double ahead = settings.decimal(modernTrail != null && following() ? "modern-path-distance" : "native-path-distance");
        double x = player.x();
        double z = player.z();
        double direction = alongTrail ? heading : Math.atan2(plan.destination.getZ() - z, plan.destination.getX() - x);
        int y = Math.clamp(player.feet().getY(), 16, 120);
        double reach = trailReach(x, z, direction, ahead);
        if (reach >= ahead) return pointAhead(x, z, direction, ahead, y);
        logShortenedFlight(ahead, reach);
        if (reach < 2 * SAMPLE_STEP) return target != null ? target : plan.destination;
        return pointAhead(x, z, direction, reach, y);
    }

    private static BlockPos pointAhead(double x, double z, double direction, double distance, int y) {
        return new BlockPos((int) Math.floor(x + Math.cos(direction) * distance), y, (int) Math.floor(z + Math.sin(direction) * distance));
    }

    private double trailReach(double x, double z, double direction, double ahead) {
        HunterGrid grid = runtime.regions().grid();
        double reach = 0;
        for (double step = SAMPLE_STEP; step <= ahead; step += SAMPLE_STEP) {
            int cx = (int) Math.floor((x + Math.cos(direction) * step) / 16);
            int cz = (int) Math.floor((z + Math.sin(direction) * step) / 16);
            if (!navigation.allowed(grid, dimension, cx, cz)) return reach;
            reach = step;
        }
        return ahead;
    }

    private void logShortenedFlight(double ahead, double reach) {
        if (ahead - reach <= OFF_TRAIL_LOG_BLOCKS || clockTick - offTrailLoggedAt < OFF_TRAIL_LOG_TICKS) return;
        offTrailLoggedAt = clockTick;
        runtime.log("OFF_TRAIL_REFUSED flightAhead=" + Math.round(ahead) + " trailReach=" + Math.round(reach));
    }

    String failure(TickContext ctx) { return ctx.bb().get(ctx.owner(), FAILURE).orElse("UNKNOWN: no recorded failure"); }

    void observeVisibleTrail(TickContext ctx) {
        if (modernTrail == null || !following()) return;
        int radius = player.viewDistance();
        if (modernTrail.observe(ctx, runtime.regions().grid(), dimension, navigation, radius, tuning())) {
            runtime.trace(HunterViewTrace.format(modernTrail.view(), modernTrail.steadyHeading(), modernTrail.approach(), modernTrail.followed()));
            addModernFrontiers(modernTrail.view());
        }
    }

    void addModernFrontiers(HunterVisibleTrail view) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return;
        int radius = player.viewDistance();
        for (HunterTrailBranch branch : view.otherBranches()) {
            if (branch.towardHighway() || HunterExploration.visitedWithin(grid, branch.cell(), settings.integer("modern-visited-chunks"))) continue;
            if (view.chosen() != null && Math.abs(Math.IEEEremainder(branch.heading() - view.chosen().heading(), 2 * Math.PI)) < Math.toRadians(45)) continue;
            boolean known = grid.frontier.values().stream().anyMatch(frontier -> frontier.segment().isEmpty()
                && Math.hypot(HunterCell.x(frontier.target()) - HunterCell.x(branch.cell()), HunterCell.z(frontier.target()) - HunterCell.z(branch.cell())) < radius);
            if (known) continue;
            int x = HunterCell.x(branch.cell());
            int z = HunterCell.z(branch.cell());
            grid.putFrontier(new HunterFrontier("modern:" + x + "," + z, "", "", branch.cell(), branch.heading(), 1, player.epochMs()));
        }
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
        if (Double.isNaN(trailStartX)) {
            trailStartX = ctx.sensors().x();
            trailStartZ = ctx.sensors().z();
        }
        trailMaximum = Math.max(trailMaximum, Math.hypot(ctx.sensors().x() - trailStartX, ctx.sensors().z() - trailStartZ) / 16);
        if (trailMaximum - trailProven < 1) return;
        trailProven = trailMaximum;
        trailGainAt = ctx.tick();
        ctx.progress("hunter trail advance=" + trailMaximum + " chunks");
    }
}
