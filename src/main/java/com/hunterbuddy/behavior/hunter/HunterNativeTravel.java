package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Scope;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.BaritoneElytraTo;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;
import com.hunterbuddy.behavior.nodes.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.trees.FlightEquipmentTree;
import com.hunterbuddy.behavior.trees.FlightTakeoffTree;
import com.hunterbuddy.behavior.trees.GroundTravel;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterNativeTravel extends Composite {
    private static final Key<BlockPos> DESTINATION = new Key<>("hunter-native-destination", BlockPos.class, Scope.OWNER, false);
    private final FlightPlan plan;
    private final HunterSettings settings;
    private final Supplier<BlockPos> destination;
    private final Consumer<String> log;
    private final HunterFlightDistance distance;
    private Stage stage;
    private boolean initialized;
    private BlockPos commanded;
    private double commandedHeading;
    private String pendingReason;

    public HunterNativeTravel(FlightPlan plan, HunterSettings settings, Supplier<BlockPos> destination, Consumer<String> log, HunterFlightDistance distance) {
        super("hunter-native-elytra-travel",
            new Sequence("hunter-native-equip-and-takeoff", FlightEquipmentTree.wear(plan, true), FlightEquipmentTree.rockets(plan), FlightTakeoffTree.build(plan)),
            new Timeout(settings.integer("mission-minutes") * 1200, new WithLease(Set.of(Resource.BARITONE, Resource.ROCKETS), LeasePolicy.WAIT,
                new BaritoneElytraTo(DESTINATION, plan.baritone, plan.outputs).limit(settings.integer("mission-minutes") * 1200))),
            new Deferred("hunter-finish-native-arrival-on-foot", () -> GroundTravel.horizontal(plan.destination, plan.baritone, plan.outputs)),
            FlightEquipmentTree.wear(plan, false), new HunterNativeLanding(plan, settings));
        this.plan = plan; this.settings = settings; this.destination = destination; this.log = log; this.distance = distance;
    }

    @Override
    protected void onStart(TickContext ctx) {
        initialized = false; stage = Stage.PREPARE; commanded = null;
        pendingReason = null;
        activation().defer(() -> plan.outputs.flight().releasePilot(ctx.owner()));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        try {
            if (!initialized) {
                if (settings.decimal("native-advance-distance") >= settings.decimal("native-path-distance")) {
                    return fail(FailureCode.REFUSED, "native advance distance must be smaller than native path distance");
                }
                plan.initialize(ctx);
                plan.outputs.flight().releasePilot(ctx.owner());
                plan.outputs.flight().claim(ctx.owner(), plan::rocketReserve);
                plan.outputs.inventory().observePlayer();
                initialized = true;
            }
            if (!plan.worldKey.equals(plan.world.storageKey())) return fail(FailureCode.REFUSED, "native flight belongs to another world");
            plan.observer.accept(ctx);
            if ((!plan.cruiseThrough || plan.returning) && stage != Stage.LANDING && stage != Stage.GROUND && stage != Stage.FINISH
                && ctx.sensors().gliding() && plan.distance(plan.destination) <= settings.decimal("native-arrival-distance")) {
                children().get(1).halt(ctx, ExitReason.COMPLETED);
                stage = Stage.LANDING;
                log.accept("NATIVE_LANDING_HANDOFF distance=" + plan.distance(plan.destination));
            }
            if (stage == Stage.LANDING) {
                NodeResult landed = children().get(4).execute(ctx);
                if (!(landed instanceof Success)) return landed;
                stage = Stage.GROUND;
            }
            if ((!plan.cruiseThrough || plan.returning) && ctx.sensors().onGround() && !ctx.sensors().gliding()
                && (stage != Stage.PREPARE || plan.distance(plan.destination) <= 12)) {
                if (stage == Stage.FLY || stage == Stage.LANDING) children().get(1).halt(ctx, ExitReason.COMPLETED);
                stage = plan.distance(plan.destination) <= 12 ? Stage.FINISH : Stage.GROUND;
            }
            if (stage == Stage.GROUND) {
                NodeResult ground = children().get(2).execute(ctx);
                if (!(ground instanceof Success)) return ground;
                stage = Stage.FINISH;
            }
            if (stage == Stage.FINISH) return children().get(3).execute(ctx);
            if (!plan.returning && (!plan.outputs.flight().rocketAvailable() || plan.totalDurability() <= plan.returnWear() + 16)) {
                return fail(FailureCode.BUDGET, "native flight return reserve reached");
            }
            if (stage == Stage.FLY && plan.maintenanceNeeded()) {
                children().get(1).halt(ctx, ExitReason.PREEMPTED);
                children().getFirst().resetMemory();
                stage = Stage.PREPARE; commanded = null; pendingReason = null;
            }
            if (stage == Stage.PREPARE) {
                NodeResult prepared = children().getFirst().execute(ctx);
                if (!(prepared instanceof Success)) return prepared;
                children().get(1).resetMemory();
                stage = Stage.FLY;
            }
            BlockPos desired = plan.returning ? plan.home : destination.get();
            if (desired == null) return fail(FailureCode.NO_OPTION, "native flight target missing");
            double heading = Math.atan2(desired.getZ() - ctx.sensors().z(), desired.getX() - ctx.sensors().x());
            double turn = Math.abs(Math.toDegrees(Math.atan2(Math.sin(heading - commandedHeading), Math.cos(heading - commandedHeading))));
            String reason = commanded == null ? "INITIAL" : pendingReason != null || commanded.equals(desired) ? null
                : retargetReason(Math.hypot(commanded.getX() - ctx.sensors().x(), commanded.getZ() - ctx.sensors().z()), turn,
                    settings.decimal("native-advance-distance"), settings.decimal("native-turn-angle"));
            if (reason != null) {
                commanded = desired.toImmutable(); commandedHeading = heading; pendingReason = reason;
                ctx.bb().set(ctx.owner(), DESTINATION, commanded);
            }
            NodeResult result = children().get(1).execute(ctx);
            if (pendingReason != null && plan.baritone.ownsFlight(commanded)) {
                log.accept("NATIVE_PATH_TO reason=" + pendingReason + " target=" + commanded.toShortString() + " travelledSincePrevious=" + distance.command());
                pendingReason = null;
            }
            if (result instanceof Success && plan.cruiseThrough && !plan.returning) {
                children().get(1).resetMemory(); children().getFirst().resetMemory();
                stage = Stage.PREPARE; commanded = null;
                return new Running("native trail goal reached; advancing lookahead");
            }
            return result;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (IllegalStateException ex) { return fail(FailureCode.FAULT, ex.getMessage()); }
    }

    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) {
        if (initialized && !plan.outputs.flight().ownsPilot(ctx.owner())) plan.outputs.flight().claim(ctx.owner(), plan::rocketReserve);
    }

    public static String retargetReason(double distanceToCurrent, double turnDegrees, double advanceDistance, double turnAngle) {
        if (turnDegrees > turnAngle) return "HEADING_TURN";
        return distanceToCurrent < advanceDistance ? "DESTINATION_NEAR" : null;
    }

    private enum Stage { PREPARE, FLY, LANDING, GROUND, FINISH }
}
