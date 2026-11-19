package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Sensors;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class HunterCheckContext {
    public static final Key<String> CHECK_FAILURE = new Key<>("hunter-check-failure", String.class, Scope.OWNER, false);
    final HunterRoute route;
    final String node;
    final HunterDimension originDimension;
    final HunterDimension targetDimension;
    final HunterNode skipNode;
    final HunterCrossing inPlaceFor;
    final HunterCrossing returnCrossing;
    final String id = UUID.randomUUID().toString();
    final long startedAt = System.currentTimeMillis();
    final HunterCheckStages stages = new HunterCheckStages(startedAt);
    final Set<String> flags = new HashSet<>();
    final List<BlockPos> placed = new ArrayList<>();
    final Map<Long, ChunkEra> eras = new HashMap<>();
    final Map<HunterSignal.Kind, Long> signals = new EnumMap<>(HunterSignal.Kind.class);
    HunterCheckPoint nether;
    HunterCheckPoint source;
    HunterCheckPoint expected;
    HunterCheckPoint destination;
    HunterCheckPoint returnArrival;
    HunterPortalSite site;
    HunterPortalShape sourcePortal;
    HunterPortalShape destinationPortal;
    HunterCheckRecord.Result result = HunterCheckRecord.Result.ABORTED;
    String detail = "check started";
    long arrivedAt;
    long departedAt;
    boolean fatal;
    boolean persisted;
    boolean committed;
    String failedStage;
    boolean atArea;
    boolean siteReached;
    boolean returned;
    BlockPos exit;
    boolean persistFailed;
    boolean returnPortalSearched;
    final HunterCrossingAim aim = new HunterCrossingAim();
    final HunterReusedPortal reused = new HunterReusedPortal();
    final HunterAirPlatform platform = new HunterAirPlatform();
    final HunterDropFlight drop = new HunterDropFlight();
    IntSupplier crossingTicks = () -> 0;
    IntSupplier approachTicks = () -> 0;
    private boolean interruptedSaved;

    HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point) {
        this(route, node, point, null, null);
    }

    static HunterCheckContext inPlace(HunterRoute route, HunterCrossing arrival) {
        return new HunterCheckContext(route, null, HunterCheckPoint.at(route.player.feet()), null, arrival);
    }

    HunterCheckContext(HunterRoute route, HunterCrossing crossing) {
        this(route, route.skips.stream().filter(node -> node.dimension == crossing.from() && node.id.equals(crossing.candidate()))
            .findFirst().orElse(null), crossing.destination(), crossing, null);
    }

    private HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point, HunterCrossing returnCrossing, HunterCrossing inPlaceFor) {
        this.route = route;
        this.node = route.dimension() + ":" + (inPlaceFor != null ? "here:" + inPlaceFor.id() : node == null ? "return:" + returnCrossing.id() : node.id);
        this.returnCrossing = returnCrossing;
        this.inPlaceFor = inPlaceFor;
        originDimension = route.dimension();
        targetDimension = returnCrossing == null ? originDimension.opposite() : returnCrossing.from();
        skipNode = node;
        source = point;
        nether = originDimension == HunterDimension.NETHER ? point : projected(point);
        expected = projected(point);
        flags.add("SKIP_CROSSING");
        if (returnCrossing != null) flags.add("RETURN_CROSSING");
    }

    HunterCheckPoint projected(HunterCheckPoint point) {
        return originDimension == HunterDimension.NETHER ? point.overworld() : new HunterCheckPoint(point.x() / 8, point.y(), point.z() / 8);
    }

    void begin(String next) {
        stages.enter(next, System.currentTimeMillis());
        route.runtime.log("PORTAL_STAGE check=" + id + " stage=" + next + route.operationPosition());
        route.runtime.display().checkLines(List.of("Portal check=" + next + " target=" + expected.x() + "," + expected.z()));
    }

    void finishStage() { stages.close(System.currentTimeMillis()); }

    void saveInterrupted(ExitReason reason) {
        if (persisted || interruptedSaved) return;
        if (started()) {
            if (!placed.isEmpty()) flags.add("SOURCE_FRAME_REMAINS");
            if (!flags.contains("PERSIST_FAILED")) abort("check interrupted: " + reason,
                returning() && !returned
                    ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
            finishStage();
            route.runtime.checks().persistCheck(this, true).exceptionally(ex -> {
                route.runtime.log("PORTAL_INTERRUPTED_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
            interruptedSaved = true;
        } else if (!committed) {
            abort("candidate interrupted: " + reason, HunterCheckRecord.Result.ABORTED);
            route.runtime.checks().persistCheck(this, true).exceptionally(ex -> {
                route.runtime.log("PORTAL_CANDIDATE_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
            interruptedSaved = true;
        }
    }

    String diag = "";
    BlockPos unloadedPoint;
    boolean budgetAbort;
    boolean transientAbort;

    String takeDiag(String fallback) {
        String line = diag.isEmpty() ? "reason=" + fallback + " target=unknown" : diag;
        diag = "";
        return line;
    }

    void abort(String reason, HunterCheckRecord.Result failure) {
        if (!transientAbort && reused.present() && aim.lastAttemptUsed()) route.failedPortals.add(HunterPortalGeometry.portalKey(originDimension, reused.portal()));
        failedStage = stages.current();
        if (result == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL || result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) flags.add("OBSERVED_" + result);
        result = failure; detail = reason;
        fatal |= route.runtime.world().dimension() != originDimension || failure == HunterCheckRecord.Result.FAILED_RETURN;
        route.runtime.log("PORTAL_ABORT check=" + id + " result=" + result + " reason=" + reason);
        route.runtime.log("CROSSING_DIAG phase=abort check=" + id + " " + takeDiag(reason));
        route.crossingFailure = reason;
    }

    public boolean started() { return stages.started(); }
    public boolean finished() { return persisted || persistFailed; }
    public boolean failed() { return failedStage != null; }
    public boolean readyToPersist() { return returned; }
    public boolean returning() { return returnCrossing != null; }
    boolean inPlace() { return inPlaceFor != null; }
    public boolean inDestination() { return arrivedAt > 0; }
    public boolean returnOffset() {
        return returning() && !returned && inDestination() && HunterDimension.from(route.player.dimensionKey()) == returnCrossing.from()
            && returnOffsetChunks() > route.settings.integer("return-arrival-chunks");
    }
    double returnOffsetChunks() { return Math.hypot(route.player.x() - returnCrossing.source().x(), route.player.z() - returnCrossing.source().z()) / 16; }
    public boolean sourcePortalLit() { return sourcePortal != null; }
    public boolean frameComplete() { return site != null && placed.containsAll(site.frame()); }
    public boolean frameSiteReached() { return siteReached; }
    public boolean atCheckArea() { return atArea; }
    boolean freePlatformStanding() { return platform.standing() && !reused.present(); }
    boolean insideReusedPortal() {
        HunterPortalShape shape = reused.shape();
        return shape != null && shape.contains(route.world.feet()) && HunterPortalShape.portal(route.world, route.world.feet());
    }
    boolean seenPortalReadable() { return reused.unread() && route.world.loaded(HunterPortalGeometry.portalPoint(reused.portal())); }
    boolean readyToAnchor() { return atArea && !platform.standing() && !reused.present(); }
    boolean targetUnchosen() { return !aim.chosen(); }
    boolean airApproachFinished() { return failed() || sourcePortalLit() || frameSiteReached(); }
    boolean groundedAtNewSite(Sensors sensors) {
        return readyToAnchor() && !reused.present() && sensors.onGround() && HunterGroundBelow.dryFloorUnderfoot(route.world);
    }
    boolean returnPortalUnsearched() { return !returnPortalSearched; }
    boolean interiorBlocked() { return site != null && !site.blockedInterior(route.world).isEmpty(); }
    boolean noFrameBlockPlaced() { return site == null || site.frame().stream().noneMatch(placed::contains); }
    boolean crossingAttemptsLeft() { return aim.attemptsLeft(); }
    BlockPos recoveryAnchor() { return platform.standing() ? platform.cell() : drop.anchor; }
    HunterCheckRecord.Result returnFailure() { return returning() ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.FAILED_PLACEMENT; }
    public HunterPortalShape portal(HunterDimension target) { return target == targetDimension ? sourcePortal : destinationPortal; }
    public boolean passageConfirmed(HunterDimension target) { return target == targetDimension ? arrivedAt > 0 : returned; }
    public boolean passageArrived() { return route.passage.arrived(); }
    public boolean passageExpired() { return route.passage.expired(); }
    public boolean cooldownOutsidePortal() {
        return cooldownInsidePortal() && !portalContact();
    }
    boolean portalContact() {
        Box box = route.world.client().player.getBoundingBox();
        for (BlockPos pos : BlockPos.iterate(BlockPos.ofFloored(box.minX, box.minY, box.minZ),
            BlockPos.ofFloored(box.maxX, box.maxY, box.maxZ))) {
            if (box.intersects(new Box(pos)) && HunterPortalShape.portal(route.world, pos)) return true;
        }
        return false;
    }
    public boolean cooldownInsidePortal() { return !route.passage.armed() && route.world.client().player.hasPortalCooldown(); }
    public boolean portalCooldownOver() { return !route.world.client().player.hasPortalCooldown(); }

    HunterCheckRecord record() {
        Map<String, Long> durations = stages.durationsAt(System.currentTimeMillis());
        return new HunterCheckRecord(id, node, nether, expected, destination, startedAt, System.currentTimeMillis() - startedAt,
            durations, result, flags, HunterCheckRecord.Coverage.around(nether), eras, signals, detail, List.of(), targetDimension);
    }
}
