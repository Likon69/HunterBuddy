package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.flight.takeoff.HunterPortalPlatformTakeoff;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flight.BaritoneElytraTo;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public class HunterNativeCourse {
    private static final Key<String> FAILURE = new Key<>("hunter-native-failure", String.class, Scope.OWNER, false);
    private static final Key<BlockPos> DESTINATION = new Key<>("hunter-native-destination", BlockPos.class, Scope.OWNER, false);
    private final FlightPlan plan;
    private final HunterSettings settings;
    private final Supplier<BlockPos> destination;
    private final Consumer<String> log;
    private final HunterFlightDistance flightDistance;
    private final HunterRetargetRule retargets;
    private final java.util.function.BooleanSupplier flightHeld;
    private final HunterNativeTakeoff takeoffState = new HunterNativeTakeoff();
    private final HunterNativeFlightState flightState = new HunterNativeFlightState();
    private final HunterNativeCommand commandState = new HunterNativeCommand();
    private final HunterNativeRelaunch relaunchState = new HunterNativeRelaunch();

    private final java.util.function.Predicate<BlockPos> ownShaft;
    private final java.util.function.Predicate<Sensors> ownPlatform;
    private final HunterPortalPlatformTakeoff portalTakeoff;
    private static final int MAX_TAKEOFF_RETRIES = 3;
    private static final int TAKEOFF_PILLAR_BLOCKS = 3;

    public HunterNativeCourse(FlightPlan plan, HunterSettings settings, Supplier<BlockPos> destination,
                              Consumer<String> log, HunterFlightDistance flightDistance, java.util.function.BooleanSupplier flightHeld,
                              java.util.function.Predicate<BlockPos> ownShaft, java.util.function.Predicate<Sensors> ownPlatform, HunterPortalPlatformTakeoff portalTakeoff) {
        this.portalTakeoff = portalTakeoff;
        this.plan = plan;
        this.flightHeld = flightHeld;
        this.ownShaft = ownShaft;
        this.ownPlatform = sensors -> ownPlatform.test(sensors) || portalTakeoff.standingOnPlatform(sensors);
        this.settings = settings;
        this.destination = destination;
        this.log = log;
        this.flightDistance = flightDistance;
        retargets = new HunterRetargetRule(settings);
    }

    boolean flightHeld() { return flightHeld.getAsBoolean(); }

    java.util.function.Predicate<BlockPos> ownShaft() { return ownShaft; }

    java.util.function.Predicate<Sensors> ownPlatform() { return ownPlatform; }

    HunterPortalPlatformTakeoff portalTakeoff() { return portalTakeoff; }

    public Node flight() {
        return new BaritoneElytraTo(DESTINATION, plan.baritone(), plan.outputs(), this::noteAirborne).limit(Integer.MAX_VALUE);
    }

    public BlockPos nextTarget(HunterNativeTargetWait wait) { return wait.observe(destination.get()); }

    public boolean initialTargetRequired() { return true; }
    public String selectionTrace() { return "none"; }

    public String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        return retargets.reason(distanceToCommanded(ctx.sensors()), turnTo(heading), deviationFromCommanded(desired), ctx.tick());
    }

    boolean finished() { return flightState.arrived() || failed() && !takeoffRecoveryDue() && !takeoffStuck() && !relaunchDue(); }
    boolean relaunchDue() { return hasGoal() && relaunchState.pending(); }
    void enableRelaunch() { relaunchState.enable(); }
    void judgeRelaunch(Sensors sensors) {
        relaunchState.judge(flightState.failureCode() == FailureCode.UNREACHABLE && sensors.onGround() && !sensors.gliding()
            && commandState.commanded() != null && distanceToCommanded(sensors) > BaritoneElytraTo.ARRIVAL_RANGE, plan.course().destination());
    }
    void relaunch() {
        BlockPos goal = plan.course().destination();
        int attempt = relaunchState.begin(goal);
        log.accept("FLIGHT_RELAUNCH reason=landed en route attempt=" + attempt + "/" + HunterNativeRelaunch.MAX_RELAUNCHES
            + " remaining=" + Math.round(plan.distance(goal)));
        flightState.clearFailure();
    }
    void noteArrived() {
        flightState.noteArrived();
        relaunchState.reset();
    }
    boolean takeoffRecoveryDue() { return flightState.failureCode() == FailureCode.TAKEOFF_FAILED && takeoffState.takeoffAttempts() < MAX_TAKEOFF_RETRIES; }
    boolean takeoffStuck() { return flightState.failureCode() == FailureCode.TAKEOFF_FAILED && takeoffState.takeoffAttempts() >= MAX_TAKEOFF_RETRIES
        && !takeoffState.takeoffStopped(); }
    HunterTakeoffExit stuckExit() { return HunterTakeoffExit.choose(takeoffState.stuckPillared(), pillarAvailable(), spareObsidian(), TAKEOFF_PILLAR_BLOCKS); }
    int spareObsidian() { return Math.max(0, plan.world().count(Items.OBSIDIAN) - ConsumablePolicy.OBSIDIAN_RESERVE); }
    String stuckReason() { return "takeoff failed after " + MAX_TAKEOFF_RETRIES + " retries"; }
    public void noteAirborne() {
        takeoffState.noteAirborne();
        portalTakeoff.noteFlew();
        relaunchState.noteAirborne();
    }
    boolean pillarDry(Sensors sensors) {
        return !sensors.inLava() && pillarColumnDry();
    }
    boolean pillarAvailable() {
        BlockPos feet = plan.world().feet();
        if (!HunterRegearBox.floorFilled(plan.world(), feet.down())
            || !plan.world().state(feet.down()).getFluidState().isEmpty()) return false;
        for (int above = 2; above <= TAKEOFF_PILLAR_BLOCKS + 1; above++) {
            if (!plan.world().loaded(feet.up(above)) || !plan.world().cleared(feet.up(above))
                || !plan.world().state(feet.up(above)).getFluidState().isEmpty()) return false;
        }
        return pillarColumnDry();
    }
    private boolean pillarColumnDry() {
        if (takeoffState.takeoffPlatform() == null) return false;
        for (int above = 1; above <= TAKEOFF_PILLAR_BLOCKS; above++) {
            BlockPos cell = takeoffState.takeoffPlatform().up(above);
            if (!pillarCellDry(cell)) return false;
            for (Direction direction : Direction.Type.HORIZONTAL) {
                if (!pillarCellDry(cell.offset(direction))) return false;
            }
        }
        return true;
    }
    private boolean pillarCellDry(BlockPos cell) {
        return plan.world().inBounds(cell) && plan.world().loaded(cell) && !plan.world().state(cell).getFluidState().isIn(FluidTags.LAVA);
    }
    boolean failed() { return flightState.failureCode() != null; }
    boolean settingsInvalid() { return settings.decimal("native-advance-distance") >= settings.decimal("native-path-distance"); }
    private boolean hasGoal() { return plan.course().destination() != null; }
    boolean landingDue(Sensors sensors) {
        return hasGoal() && !plan.course().cruiseThrough() && sensors.gliding() && plan.distance(plan.course().destination()) <= settings.decimal("native-arrival-distance");
    }
    boolean arrivedOnFoot(Sensors sensors) {
        return hasGoal() && !plan.course().cruiseThrough() && sensors.onGround() && !sensors.gliding() && plan.distance(plan.course().destination()) <= 12;
    }
    boolean goalTooNear(Sensors sensors) {
        return hasGoal() && tooNear(sensors.onGround(), sensors.gliding(), plan.distance(plan.course().destination()), settings.decimal("air-arrival-blocks"));
    }
    boolean goalInThePlayersChunk(Sensors sensors) {
        BlockPos goal = plan.course().destination();
        return hasGoal() && goal.getX() >> 4 == (int) Math.floor(sensors.x()) >> 4 && goal.getZ() >> 4 == (int) Math.floor(sensors.z()) >> 4;
    }
    static boolean tooNear(boolean onGround, boolean gliding, double distance, double limit) { return onGround && !gliding && distance < limit; }
    boolean landedAway(Sensors sensors) {
        return hasGoal() && !plan.course().cruiseThrough() && sensors.onGround() && !sensors.gliding() && flightState.launched() && plan.distance(plan.course().destination()) > 12;
    }
    boolean flightReserveReached() { return !plan.outputs().flight().rocketAvailable() || plan.totalDurability() <= plan.returnWear() + 16; }
    boolean needsPreparation() { return !flightState.prepared() || plan.equipmentNeeded(); }
    boolean flightPrepared() { return flightState.prepared(); }

    public double distanceToCommanded(Sensors sensors) {
        return Math.hypot(commandState.commanded().getX() - sensors.x(), commandState.commanded().getZ() - sensors.z());
    }

    public double deviationFromCommanded(BlockPos desired) {
        return Math.hypot(desired.getX() - commandState.commanded().getX(), desired.getZ() - commandState.commanded().getZ());
    }

    public double turnTo(double heading) {
        return Math.abs(Math.toDegrees(Math.atan2(Math.sin(heading - commandState.commandedHeading()), Math.cos(heading - commandState.commandedHeading()))));
    }

    public static Key<String> failureKey() { return FAILURE; }

    public static Key<BlockPos> destinationKey() { return DESTINATION; }

    public FlightPlan plan() { return plan; }

    public HunterSettings settings() { return settings; }

    public Supplier<BlockPos> destination() { return destination; }

    public Consumer<String> log() { return log; }

    HunterFlightDistance flightDistance() { return flightDistance; }

    public HunterRetargetRule retargets() { return retargets; }

    public static int takeoffPillarBlocks() { return TAKEOFF_PILLAR_BLOCKS; }
    HunterNativeTakeoff takeoffState() { return takeoffState; }
    public HunterNativeFlightState flightState() { return flightState; }
    public HunterNativeCommand commandState() { return commandState; }

    void resumeAfterPillar() {
        takeoffState.resumeAfterPillar();
        flightState.clearFailure();
    }
}
