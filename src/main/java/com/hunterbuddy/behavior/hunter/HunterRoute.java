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
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.BlockPos;

public final class HunterRoute {
    public static final Key<String> FAILURE = new Key<>("hunter-route-failure", String.class, Scope.OWNER, false);
    private static final long WAITING_TICKS = 40;
    private static final long TRAIL_PROGRESS_TICKS = 60 * 20L;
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
    final Set<String> deferred = new HashSet<>();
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
        if (approachExhausted(key)) return false;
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
    boolean modernLost() { return modernTrail != null && following() && (modernTrail.view() == null || modernTrail.view().lost())
        && (modernTrail.arrival() || modernTrail.endProbeDistance() >= settings.integer("modern-probe-chunks") * 16.0); }
    boolean modernProbeStraight() { return modernTrail != null && following() && modernTrail.straightDue(); }
    boolean modernProbeAway() { return modernTrail != null && following() && modernTrail.awayDue(); }
    boolean modernProbeEnd() { return modernTrail != null && following() && modernTrail.endProbeDue(); }
    boolean modernProbesExhausted() { return modernTrail != null && following() && modernTrail.probesExhausted(); }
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
    boolean frontiersExhausted() { return noCurrentBranch() && frontierExhausted; }
    boolean noBranch() { return true; }
    private boolean noCurrentBranch() { return lastKnown == null && !frontierChosen(); }

    void refresh(long tick) { routeTick = tick; measuredTuning = settings.tuning(); }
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
        dimension = nextDimension;
        if (previous != null && previous != dimension) runtime.log("ROUTE_DIMENSION_SWITCH from=" + previous + " to=" + dimension);
        if (stateRestored) logRestored(applyBranch());
    }

    void completeReturn(HunterCrossing crossing) {
        if (dimension != crossing.from()) switchDimension(crossing.from());
        arrival = false;
        markAcquired();
        if (crossings.removeIf(known -> known.id().equals(crossing.id()))) runtime.log("CROSSING_RETURNED crossing=" + crossing.id());
    }

    HunterPilotState pilotState() {
        Map<HunterDimension, HunterBranchState> snapshot = new EnumMap<>(branches);
        if (dimension != null) snapshot.put(dimension, branchState());
        return new HunterPilotState(1, attempts, deferred, snapshot, runtime.found().reported(), skips.stream().map(HunterSkip::at).toList(), crossings, false, endCandidate);
    }

    void restore(HunterPilotState state) {
        runtime.found().restore(state.reportedSites());
        attempts.clear();
        attempts.putAll(state.attempts());
        deferred.clear();
        deferred.addAll(state.deferred());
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

    void aimProbe(TickContext ctx) {
        double ahead = settings.decimal("modern-path-distance");
        aim(new BlockPos((int) Math.floor(ctx.sensors().x() + Math.cos(heading) * ahead), ctx.sensors().feetY(),
            (int) Math.floor(ctx.sensors().z() + Math.sin(heading) * ahead)), ctx);
    }

    void aim(BlockPos destination, TickContext ctx) {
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

    HunterFrontier best() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return null;
        int radius = paths.radius();
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<FrontierCandidate> candidates = new ArrayList<>();
        int rank = 0;
        for (HunterFrontier branch : grid.frontier.values()) {
            int originalRank = rank++;
            if (deferred.contains(branch.id())) continue;
            if (branch.segment().isEmpty() && HunterExploration.visitedWithin(grid, branch.target(), settings.integer("modern-visited-chunks"))) continue;
            if (attempts.getOrDefault(branch.id(), 0) >= settings.integer("branch-attempts")) continue;
            if (!(highways.distance(dimension, branch.target()) > tuning().highwayTolerance())) continue;
            HunterSegment candidate = grid.segments.get(branch.segment());
            if (candidate != null && (grid.traversed.contains(candidate.id()) || follows(grid, candidate))) continue;
            double lower = Math.max(0, distance(branch.target()) - radius - 1);
            double bound = branch.priority() > 0 ? branch.priority() / (1 + lower) : Double.POSITIVE_INFINITY;
            candidates.add(new FrontierCandidate(branch, bound, originalRank));
        }
        candidates.sort(Comparator.comparingDouble(FrontierCandidate::bound).reversed().thenComparingInt(FrontierCandidate::rank));
        HunterFrontier best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        int bestRank = Integer.MAX_VALUE;
        for (FrontierCandidate candidate : candidates) {
            if (best != null && candidate.bound() < bestScore) break;
            HunterFrontier branch = candidate.branch();
            double length = travelDistance(grid, player.x() / 16, player.z() / 16, branch.target(), cells);
            if (!knownFrontierPath(grid, branch, length)) continue;
            double score = branch.priority() / (1 + length);
            int order = Double.compare(score, bestScore);
            if (best == null || order > 0 || order == 0 && candidate.rank() < bestRank) {
                best = branch;
                bestScore = score;
                bestRank = candidate.rank();
            }
        }
        return best;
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
        if (unknownFrontiers.add(branch.id())) runtime.log("FRONTIER_SKIPPED_UNKNOWN_PATH id=" + branch.id() + " distance=" + distance(branch.target())
            + " reason=" + unreachableReason(branch.target()));
        return false;
    }

    double travelDistance(HunterGrid grid, double x, double z, long key) {
        if (paths.straight(grid, dimension, x, z, key)) return distance(key);
        return approachExhausted(key) ? Double.POSITIVE_INFINITY : paths.fieldLength(grid, dimension, x, z, key);
    }

    double travelDistance(HunterGrid grid, double x, double z, long key, Long2ByteMap cells) {
        if (paths.straight(grid, dimension, x, z, key, cells)) return distance(key);
        return approachExhausted(key) ? Double.POSITIVE_INFINITY : paths.fieldLength(grid, dimension, x, z, key);
    }

    boolean approachExhausted(long key) { return approachFailures.getOrDefault(key, 0) >= settings.integer("branch-attempts"); }

    String unreachableReason(long key) { return approachExhausted(key) ? "approach" : paths.blocked(); }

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
        if (saved == null) {
            long now = player.nowMs();
            if (savedReadAt != Long.MIN_VALUE && now - savedReadAt < settings.integer("frontier-read-seconds") * 1000L) return false;
            Set<String> excluded = new HashSet<>(deferred);
            excluded.addAll(unknownFrontiers);
            excluded.addAll(visitedFrontiers);
            attempts.forEach((id, visits) -> { if (visits >= settings.integer("branch-attempts")) excluded.add(id); });
            HunterGrid grid = runtime.regions().grid();
            if (grid != null) for (String id : grid.traversed) { excluded.add(id + ":A"); excluded.add(id + ":B"); }
            if (grid != null) for (HunterFrontier branch : grid.frontier.values()) {
                if (branch.segment().isEmpty() && HunterExploration.visitedWithin(grid, branch.target(), settings.integer("modern-visited-chunks"))) excluded.add(branch.id());
            }
            saved = runtime.regions().savedFrontier(player.feet().getX(), player.feet().getZ(), excluded);
            savedReadAt = now;
            return false;
        }
        if (!saved.isDone()) return false;
        try { next = saved.join(); }
        catch (RuntimeException ex) {
            runtime.log("FRONTIER_READ_FAILED reason=" + ex.getMessage());
            saved = null;
            throw ex;
        }
        if (next != null && next.segment().isEmpty()) {
            HunterGrid grid = runtime.regions().grid();
            if (grid != null && HunterExploration.visitedWithin(grid, next.target(), settings.integer("modern-visited-chunks"))) {
                if (visitedFrontiers.add(next.id())) runtime.log("FRONTIER_SKIPPED_VISITED id=" + next.id() + " distance=" + distance(next.target()));
                next = null;
                saved = null;
                savedReadAt = Long.MIN_VALUE;
                return false;
            }
        }
        if (next != null && !knownFrontierPath(runtime.regions().grid(), next)) {
            if (fieldPending) { next = null; return false; }
            next = null;
            saved = null;
            savedReadAt = Long.MIN_VALUE;
            return false;
        }
        return true;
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
        boolean modern = era() == ChunkEra.MODERN_STORED;
        double endCorridor = modern ? settings.integer("modern-highway-corridor") : tuning().highwayTolerance();
        boolean late = modern && modernTrail != null && modernTrail.followed() < settings.integer("modern-end-min-chunks") * 16.0;
        Long endCell = endPlace == HunterEndPlace.NONE ? null : lastKnown;
        String endReason = "lastKnown";
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY && modernTrail != null && modernTrail.approachStart() != null) {
            endCell = cellOf(modernTrail.approachStart().position());
            endReason = "approach";
        } else if (endPlace != HunterEndPlace.NONE && turnValid()) {
            endCell = cellOf(modernTrail.turnPoint());
            endReason = "turn";
        }
        boolean retained = endCell != null && highways.distance(dimension, endCell) > endCorridor
            && skipMemory.retainEnd(endCell, era(), segment == null ? List.of() : List.of(segment.id()), late, endReason);
        if (confirmed && segment != null && grid != null) {
            grid.traversed.add(segment.id());
            grid.removeFrontier(segment.id() + ":A");
            grid.removeFrontier(segment.id() + ":B");
            long anchor = segment.centerline().get(segment.centerline().size() / 2);
            grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
            runtime.regions().complete(segment);
        }
        if (!confirmed && segment != null) {
            deferred.add(segment.id() + ":A");
            deferred.add(segment.id() + ":B");
        }
        runtime.log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason + " end=" + (retained ? endReason : "none"));
        clearBranch();
        if (hadBranch) ctx.progress("hunter branch finished: " + reason);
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
        return new BlockPos((int) Math.floor(x + Math.cos(direction) * ahead),
            Math.clamp(player.feet().getY(), 16, 120), (int) Math.floor(z + Math.sin(direction) * ahead));
    }

    String failure(TickContext ctx) { return ctx.bb().get(ctx.owner(), FAILURE).orElse("UNKNOWN: no recorded failure"); }

    void observeVisibleTrail(TickContext ctx) {
        if (modernTrail == null || !following()) return;
        int radius = player.viewDistance();
        boolean probing = modernTrail.probing();
        if (modernTrail.observe(ctx, runtime.regions().grid(), dimension, navigation, radius, tuning())) {
            if (probing && !modernTrail.probing()) runtime.log("PROBE_FOUND");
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
