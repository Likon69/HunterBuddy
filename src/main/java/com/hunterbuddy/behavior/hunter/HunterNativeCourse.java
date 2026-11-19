package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.BaritoneElytraTo;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.registry.tag.FluidTags;

public class HunterNativeCourse {
    public static final Key<String> FAILURE = new Key<>("hunter-native-failure", String.class, Scope.OWNER, false);
    public static final Key<BlockPos> DESTINATION = new Key<>("hunter-native-destination", BlockPos.class, Scope.OWNER, false);
    final FlightPlan plan;
    final HunterSettings settings;
    final Supplier<BlockPos> destination;
    final Consumer<String> log;
    final HunterFlightDistance flightDistance;
    final HunterRetargetRule retargets;
    Supplier<String> sendNote = () -> "";
    private static final int MAX_TAKEOFF_RETRIES = 3;
    static final int TAKEOFF_PILLAR_BLOCKS = 3;
    double takeoffPillarY;
    BlockPos takeoffPlatform;
    int takeoffAttempts;
    boolean stuckPillared;
    boolean takeoffStopped;
    boolean prepared;
    boolean launched;
    boolean arrived;
    FailureCode failureCode;
    String failureReason;
    BlockPos commanded;
    double commandedHeading;
    String pendingReason;
    int pendingTicks;
    HunterNativePathTrace pendingTrace = new HunterNativePathTrace(Double.NaN, Double.NaN, Double.NaN, "none");

    public HunterNativeCourse(FlightPlan plan, HunterSettings settings, Supplier<BlockPos> destination,
                              Consumer<String> log, HunterFlightDistance flightDistance) {
        this.plan = plan;
        this.settings = settings;
        this.destination = destination;
        this.log = log;
        this.flightDistance = flightDistance;
        retargets = new HunterRetargetRule(settings);
    }

    Node flight() {
        return new BaritoneElytraTo(DESTINATION, plan.baritone, plan.outputs, this::noteAirborne).limit(Integer.MAX_VALUE);
    }

    BlockPos nextTarget(HunterNativeTargetWait wait) { return wait.observe(destination.get()); }

    boolean initialTargetRequired() { return true; }
    String selectionTrace() { return "none"; }

    String retargetReason(TickContext ctx, BlockPos desired, double heading) {
        return retargets.reason(distanceToCommanded(ctx.sensors()), turnTo(heading), deviationFromCommanded(desired), ctx.tick());
    }

    boolean finished() { return arrived || failed() && !takeoffRecoveryDue() && !takeoffStuck(); }
    boolean takeoffRecoveryDue() { return failureCode == FailureCode.TAKEOFF_FAILED && takeoffAttempts < MAX_TAKEOFF_RETRIES; }
    boolean takeoffStuck() { return failureCode == FailureCode.TAKEOFF_FAILED && takeoffAttempts >= MAX_TAKEOFF_RETRIES && !takeoffStopped; }
    HunterTakeoffExit stuckExit() { return HunterTakeoffExit.choose(stuckPillared, pillarAvailable(), spareObsidian(), TAKEOFF_PILLAR_BLOCKS); }
    int spareObsidian() { return Math.max(0, plan.world.count(Items.OBSIDIAN) - ConsumablePolicy.OBSIDIAN_RESERVE); }
    String stuckReason() {
        if (stuckPillared) return "takeoff failed again after the pillar";
        return pillarAvailable() ? "not enough obsidian above the reserve to pillar" : "no free column to pillar at this spot";
    }
    void noteAirborne() { takeoffAttempts = 0; }
    boolean pillarDry(Sensors sensors) {
        return !sensors.inLava() && pillarColumnDry();
    }
    boolean pillarAvailable() {
        BlockPos feet = plan.world.feet();
        if (!HunterRegearBox.floorFilled(plan.world, feet.down())
            || !plan.world.state(feet.down()).getFluidState().isEmpty()) return false;
        for (int above = 2; above <= TAKEOFF_PILLAR_BLOCKS + 1; above++) {
            if (!plan.world.loaded(feet.up(above)) || !plan.world.cleared(feet.up(above))
                || !plan.world.state(feet.up(above)).getFluidState().isEmpty()) return false;
        }
        return pillarColumnDry();
    }
    private boolean pillarColumnDry() {
        if (takeoffPlatform == null) return false;
        for (int above = 1; above <= TAKEOFF_PILLAR_BLOCKS; above++) {
            BlockPos cell = takeoffPlatform.up(above);
            if (!pillarCellDry(cell)) return false;
            for (Direction direction : Direction.Type.HORIZONTAL) {
                if (!pillarCellDry(cell.offset(direction))) return false;
            }
        }
        return true;
    }
    private boolean pillarCellDry(BlockPos cell) {
        return plan.world.inBounds(cell) && plan.world.loaded(cell) && !plan.world.state(cell).getFluidState().isIn(FluidTags.LAVA);
    }
    boolean failed() { return failureCode != null; }
    boolean settingsInvalid() { return settings.decimal("native-advance-distance") >= settings.decimal("native-path-distance"); }
    boolean landingDue(Sensors sensors) {
        return !plan.cruiseThrough && sensors.gliding() && plan.distance(plan.destination) <= settings.decimal("native-arrival-distance");
    }
    boolean arrivedOnFoot(Sensors sensors) {
        return !plan.cruiseThrough && sensors.onGround() && !sensors.gliding() && plan.distance(plan.destination) <= 12;
    }
    boolean landedAway(Sensors sensors) {
        return !plan.cruiseThrough && sensors.onGround() && !sensors.gliding() && launched && plan.distance(plan.destination) > 12;
    }
    boolean flightReserveReached() { return !plan.outputs.flight().rocketAvailable() || plan.totalDurability() <= plan.returnWear() + 16; }
    boolean needsPreparation() { return !prepared || plan.equipmentNeeded(); }
    boolean flightPrepared() { return prepared; }

    double distanceToCommanded(Sensors sensors) {
        return Math.hypot(commanded.getX() - sensors.x(), commanded.getZ() - sensors.z());
    }

    double deviationFromCommanded(BlockPos desired) {
        return Math.hypot(desired.getX() - commanded.getX(), desired.getZ() - commanded.getZ());
    }

    double turnTo(double heading) {
        return Math.abs(Math.toDegrees(Math.atan2(Math.sin(heading - commandedHeading), Math.cos(heading - commandedHeading))));
    }
}
