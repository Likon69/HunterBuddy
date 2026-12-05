package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingAim;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingSiteRule;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingOrigin;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterFindNativeLandingFloor;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalGeometry;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import net.minecraft.block.Blocks;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterReusedPortal;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterPlatformWalk;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirPlatform;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class HunterCheckContext {
    private static final Key<String> CHECK_FAILURE = new Key<>("hunter-check-failure", String.class, Scope.OWNER, false);
    private final HunterRoute route;
    private final String node;
    private final HunterDimension originDimension;
    private final HunterDimension targetDimension;
    private final HunterNode skipNode;
    private final HunterCrossing inPlaceFor;
    private boolean groundOnly;
    private final HunterCrossing returnCrossing;
    private final String id = UUID.randomUUID().toString();
    private final long startedAt = System.currentTimeMillis();
    private final HunterCheckStages stages = new HunterCheckStages(startedAt);
    private final HunterCheckJourney journey;
    private final HunterCheckPortal portalState = new HunterCheckPortal();
    private final HunterCheckOutcome outcome = new HunterCheckOutcome();

    private final HunterCrossingAim aim = new HunterCrossingAim();
    private final HunterReusedPortal reused = new HunterReusedPortal();
    private final HunterAirPlatform platform = new HunterAirPlatform();
    private final HunterPlatformWalk platformWalk = new HunterPlatformWalk(() -> drop().cut() != null);
    private final HunterDropFlight drop = new HunterDropFlight();

    public HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point) {
        this(route, node, point, null, null);
    }

    public static HunterCheckContext inPlaceOnGround(HunterRoute route, HunterCrossing arrival) {
        HunterCheckContext check = inPlace(route, arrival);
        check.groundOnly = true;
        return check;
    }

    public static HunterCheckContext inPlace(HunterRoute route, HunterCrossing arrival) {
        HunterCheckContext check = new HunterCheckContext(route, null, HunterCheckPoint.at(route.player().feet()), null, arrival);
        check.aim.excludeEarlier(route.crossingRun().crossingHold().inPlaceSites(arrival.id()));
        return check;
    }

    public HunterCheckContext(HunterRoute route, HunterCrossing crossing) {
        this(route, route.skipMemory().skipsStream().filter(node -> node.dimension() == crossing.from() && node.id().equals(crossing.candidate()))
            .findFirst().orElse(null), crossing.destination(), crossing, null);
    }

    private HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point, HunterCrossing returnCrossing, HunterCrossing inPlaceFor) {
        this.route = route;
        this.node = route.session().dimension() + ":" + (inPlaceFor != null ? "here:" + inPlaceFor.id() : node == null ? "return:" + returnCrossing.id() : node.id());
        this.returnCrossing = returnCrossing;
        this.inPlaceFor = inPlaceFor;
        originDimension = route.session().dimension();
        targetDimension = returnCrossing == null ? originDimension.opposite() : returnCrossing.from();
        skipNode = node;
        journey = new HunterCheckJourney(originDimension, point);
        outcome.addFlag("SKIP_CROSSING");
        if (returnCrossing != null) outcome.addFlag("RETURN_CROSSING");
    }

    void begin(String next) {
        stages.enter(next, System.currentTimeMillis());
        route.runtime().log("PORTAL_STAGE check=" + id + " stage=" + next + route.branch().operationPosition());
        route.runtime().display().checkLines(List.of("Portal check=" + next + " target=" + journey.expected().x() + "," + journey.expected().z()));
    }

    void finishStage() { stages.close(System.currentTimeMillis()); }

    public void saveInterrupted(ExitReason reason) {
        if (outcome.persisted() || outcome.interruptedSaved()) return;
        route.crossingRun().noteInterruption(reason);
        if (started()) {
            if (!portalState.placed().isEmpty()) outcome.addFlag("SOURCE_FRAME_REMAINS");
            if (!outcome.flags().contains("PERSIST_FAILED")) abort("check interrupted: " + reason,
                returning() && !journey.returned() && !aim.transientAbort()
                    ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
            finishStage();
            route.runtime().checks().persistCheck(this, true).exceptionally(ex -> {
                route.runtime().log("PORTAL_INTERRUPTED_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
            outcome.markInterruptedSaved();
        } else if (!outcome.committed()) {
            abort("candidate interrupted: " + reason, HunterCheckRecord.Result.ABORTED);
            route.runtime().checks().persistCheck(this, true).exceptionally(ex -> {
                route.runtime().log("PORTAL_CANDIDATE_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
            outcome.markInterruptedSaved();
        }
    }

    public void abort(String reason, HunterCheckRecord.Result failure) {
        boolean failedReusedPortal = !aim.transientAbort() && reused.present() && aim.lastAttemptUsed();
        if (failedReusedPortal) route.skipMemory().noteFailedPortal(HunterPortalGeometry.portalKey(originDimension, reused.portal()));
        outcome.abort(this, reason, failure);
        route.runtime().log("PORTAL_ABORT check=" + id + " result=" + outcome.result() + " reason=" + reason);
        route.runtime().log("CROSSING_DIAG phase=abort check=" + id + " " + aim.takeDiag(reason));
        route.crossingRun().noteCrossingFailure(reason);
    }

    public void deferForSupplies(String reason) { aim.deferForSupplies(); abort(reason, HunterCheckRecord.Result.ABORTED); }

    public boolean started() { return stages.started(); }
    public boolean finished() { return outcome.persisted() || outcome.persistFailed(); }
    public boolean failed() { return outcome.failedStage() != null; }
    public boolean readyToPersist() { return journey.returned(); }
    public boolean returning() { return returnCrossing != null; }
    public boolean inPlace() { return inPlaceFor != null; }
    public boolean groundOnly() { return groundOnly; }
    public boolean overWater() { return inPlace() && !groundOnly; }
    public boolean inDestination() { return journey.arrivedAt() > 0; }
    public boolean returnOffset() {
        return returning() && !journey.returned() && inDestination() && HunterDimension.from(route.player().dimensionKey()) == returnCrossing.from()
            && returnOffsetChunks() > route.settings().integer("return-arrival-chunks");
    }
    public double returnOffsetChunks() { return Math.hypot(route.player().x() - returnCrossing.source().x(), route.player().z() - returnCrossing.source().z()) / 16; }
    public boolean sourcePortalLit() { return portalState.sourcePortal() != null; }
    public boolean sourcePortalOut() {
        var site = portalState.site();
        if (site == null || !route.world().loaded(site.origin().up())) return false;
        return HunterPortalShape.read(route.world(), site.origin().up()) == null;
    }
    public boolean frameInWorld() {
        return portalState.site() != null && portalState.site().frame().stream().allMatch(pos -> route.world().state(pos).isOf(Blocks.OBSIDIAN));
    }
    public boolean frameComplete() { return portalState.site() != null && portalState.placed().containsAll(portalState.site().frame()); }
    public boolean frameSiteReached() { return portalState.siteReached(); }
    public boolean atCheckArea() { return journey.atArea(); }
    public boolean freePlatformStanding() { return platform.standing() && !reused.present(); }
    public boolean insideReusedPortal() {
        HunterPortalShape shape = reused.shape();
        return shape != null && shape.contains(route.world().feet()) && HunterPortalShape.portal(route.world(), route.world().feet());
    }
    public boolean seenPortalReadable() {
        if (!reused.unread() || !route.world().loaded(HunterPortalGeometry.portalPoint(reused.portal()))) return false;
        return reused.floorReady(HunterFindNativeLandingFloor.areaLoaded(route.world(), HunterPortalGeometry.portalPoint(reused.portal())), route.runState().clockTick());
    }
    boolean readyToAnchor() { return journey.atArea() && !platform.standing() && !reused.present(); }
    public boolean targetUnchosen() { return !aim.chosen(); }
    public boolean airApproachFinished() { return failed() || sourcePortalLit() || frameSiteReached(); }
    public boolean groundedAtNewSite(Sensors sensors) {
        BlockPos feet = route.world().feet();
        return readyToAnchor() && !reused.present() && sensors.onGround() && HunterGroundBelow.dryFloorUnderfoot(route.world())
            && (HunterCrossingSiteRule.nearTarget(this, sensors.x(), sensors.z()) || airAttemptFailed() && HunterCrossingSiteRule.withinOrder(this, sensors.x(), sensors.z())) && HunterAirAnchorTree.noLavaBelow(route)
            && HunterCrossingSiteRule.onTrail(this, feet.getX(), feet.getZ());
    }
    public boolean airAttemptFailed() { return aim.airPassFailed(); }
    public long distanceToTarget(Sensors sensors) {
        BlockPos target = aim.target();
        return target == null ? -1 : Math.round(Math.hypot(target.getX() + 0.5 - sensors.x(), target.getZ() + 0.5 - sensors.z()));
    }
    public boolean returnPortalUnsearched() { return !journey.returnPortalSearched(); }
    public boolean interiorBlocked() { return portalState.site() != null && !portalState.site().blockedInterior(route.world()).isEmpty(); }
    public boolean noFrameBlockPlaced() { return portalState.site() == null || portalState.site().frame().stream().noneMatch(portalState.placed()::contains); }
    public boolean crossingAttemptsLeft() { return aim.attemptsLeft(); }
    public BlockPos recoveryAnchor() { return platform.standing() ? platform.cell() : drop.anchor(); }
    public HunterCheckRecord.Result returnFailure() { return returning() ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.FAILED_PLACEMENT; }
    public HunterPortalShape portal(HunterDimension target) { return target == targetDimension ? portalState.sourcePortal() : portalState.destinationPortal(); }
    public boolean passageConfirmed(HunterDimension target) { return target == targetDimension ? journey.arrivedAt() > 0 : journey.returned(); }
    public boolean passageArrived() { return route.passage().arrived(); }
    public boolean sourcePortalOutWhileArmed() { return route.passage().armed() && !passageArrived() && sourcePortalOut(); }
    public boolean passageExpired() { return route.passage().expired(); }
    public boolean cooldownOutsidePortal() {
        return cooldownInsidePortal() && !portalContact();
    }
    public boolean portalContact() {
        Box box = route.world().client().player.getBoundingBox();
        for (BlockPos pos : BlockPos.iterate(BlockPos.ofFloored(box.minX, box.minY, box.minZ),
            BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {
            if (box.intersects(new Box(pos)) && HunterPortalShape.portal(route.world(), pos)) return true;
        }
        return false;
    }

    public boolean feetInsideOwnPortal(HunterDimension target) {
        HunterPortalShape own = portal(target);
        if (own == null) return false;
        var player = route.world().client().player;
        BlockPos feet = BlockPos.ofFloored(player.getX(), Math.floor(player.getBoundingBox().minY), player.getZ());
        return HunterPortalShape.portal(route.world(), feet) && own.contains(feet);
    }
    public boolean cooldownInsidePortal() { return !route.passage().armed() && route.world().client().player.hasPortalCooldown(); }
    public boolean portalCooldownOver() { return !route.world().client().player.hasPortalCooldown(); }

    HunterCheckRecord record() {
        Map<String, Long> durations = stages.durationsAt(System.currentTimeMillis());
        return new HunterCheckRecord(id, node, journey.nether(), journey.expected(), journey.destination(), startedAt, System.currentTimeMillis() - startedAt,
            durations, outcome.result(), outcome.flags(), HunterCheckRecord.Coverage.around(journey.nether()), outcome.eras(), outcome.signals(),
                outcome.detail(), List.of(), targetDimension);
    }

    public static Key<String> failureKey() { return CHECK_FAILURE; }

    public HunterRoute route() { return route; }

    public String node() { return node; }

    public HunterDimension originDimension() { return originDimension; }

    public HunterDimension targetDimension() { return targetDimension; }

    public HunterNode skipNode() { return skipNode; }

    public HunterCrossingOrigin crossingOrigin() {
        return skipNode != null && (skipNode.user() || route.pilot().crossingOrdered(skipNode)) ? HunterCrossingOrigin.USER_ORDER : HunterCrossingOrigin.HUNT;
    }

    HunterCrossing inPlaceFor() { return inPlaceFor; }

    public HunterCrossing returnCrossing() { return returnCrossing; }

    public String id() { return id; }

    public long startedAt() { return startedAt; }

    public HunterCheckStages stages() { return stages; }

    public HunterCrossingAim aim() { return aim; }

    public HunterReusedPortal reused() { return reused; }

    public HunterAirPlatform platform() { return platform; }
    public HunterPlatformWalk platformWalk() { return platformWalk; }

    public String placementState() {
        var world = route.world();
        var eyes = world.eyes();
        var site = portalState().site();
        return "feet=" + world.feet().toShortString() + " eyes=" + String.format(java.util.Locale.ROOT, "%.1f,%.1f,%.1f", eyes.x(), eyes.y(), eyes.z())
            + " support=" + (platform().cell() == null ? "none" : platform().cell().toShortString())
            + " anchor=" + (drop().anchor() == null ? "none" : drop().anchor().toShortString())
            + " direction=" + (site == null ? "none" : site.front().getOpposite());
    }

    public HunterDropFlight drop() { return drop; }
    public HunterCheckJourney journey() { return journey; }
    public HunterCheckPortal portalState() { return portalState; }
    public HunterCheckOutcome outcome() { return outcome; }

    public void classifyDestination(HunterPortalShape portal) {
        portalState.noteDestinationPortal(portal);
        journey.noteDestination(HunterCheckPoint.at(portal.base()));
        outcome.classifyDestination(this, portal);
    }

    public void locateReturn(HunterRoute route) {
        journey.locateReturn(route);
        portalState.noteDestinationPortal(HunterPortalShape.nearby(route.world(), returnCrossing.source().block()));
    }

    public HunterCheckRecord.Result classifyReturn(HunterPortalShape exit) { return HunterCheckRecord.classify(journey.expected(), journey.destination(), exit.corners()); }

    public void confirmReturn() {
        journey.confirmReturned();
        outcome.confirmReturn(this);
    }

    void markFailure(com.hunterbuddy.behavior.core.result.Failure typed, String stage, String failure, HunterCheckRecord.Result result) {
        aim.noteFailure(typed);
        abort(stage + ": " + failure, result);
        outcome.noteFailedStage(stage);
    }

    void resetShiftSite() {
        portalState.clearSite();
        portalState.clearSource();
        journey.leaveArea();
        portalState.noteSiteUnreached();
    }
}
