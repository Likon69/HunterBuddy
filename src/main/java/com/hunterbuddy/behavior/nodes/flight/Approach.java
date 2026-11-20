package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.probes.BlockScan;
import com.hunterbuddy.behavior.probes.FindTakeoffPoints;
import com.hunterbuddy.behavior.resource.MovementIntent;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.math.BlockPos;

import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.lifecycle.SetValue;
import com.hunterbuddy.behavior.nodes.timing.Timeout;

public final class Approach extends Action {
    private static final Key<BlockPos> ORIGIN = new Key<>("flight-landing-origin", BlockPos.class, Scope.OWNER, false);
    private static final Key<BlockScan> POINTS = new Key<>("flight-landing-points", BlockScan.class, Scope.OWNER, false);
    private final FlightPlan plan;
    private final Node probe;
    private final Node redeploy;
    private double bestHeight;

    public Approach(FlightPlan plan) {
        super("approach-without-rockets");
        this.plan = plan;
        probe = new Timeout(2400, new Sequence("find-flat-dry-landing",
            new SetValue<>(ORIGIN, ctx -> plan.course().destination()), new FindTakeoffPoints(ORIGIN, POINTS, plan.world(),
                pos -> FlightTerrain.landing(pos, plan.world()) && !plan.attempts().landingFailed(pos))));
        redeploy = new Timeout(200, new RedeployGlide(plan.world(), plan.outputs()));
        limit(3600);
    }

    @Override
    public List<Node> children() {
        return List.of(probe, redeploy);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        plan.rejectLanding();
        bestHeight = Double.POSITIVE_INFINITY;
        probe.resetMemory();
        redeploy.resetMemory();
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (ctx.sensors().onGround() || ctx.sensors().inWater()) return Success.INSTANCE;
        if (!ctx.sensors().gliding()) {
            NodeResult result = redeploy.execute(ctx);
            return result instanceof Success ? new Running("glide redeployed during approach") : result;
        }
        if (plan.nativeMovement()) return new Running("waiting for Baritone; approach never cancels its movement");
        if (plan.course().landing() != null && !FlightTerrain.landing(plan.course().landing(), plan.world())) {
            plan.rejectLanding();
            probe.halt(ctx, ExitReason.PREEMPTED);
            probe.resetMemory();
        }
        if (plan.course().landing() == null) {
            NodeResult result = probe.execute(ctx);
            circle(ctx, plan.course().destination(), 48, -3);
            if (result instanceof Running) return result;
            if (!(result instanceof Success)) return result;
            BlockPos exact = plan.world().surface(plan.course().destination().getX(), plan.course().destination().getZ());
            if (FlightTerrain.landing(exact, plan.world()) && !plan.attempts().landingFailed(exact)) plan.course().chooseLanding(exact);
            else plan.course().chooseLanding(ctx.bb().get(ctx.owner(), POINTS).orElseThrow().blocks().stream()
                .filter(pos -> FlightTerrain.landing(pos, plan.world()) && !plan.attempts().landingFailed(pos))
                .min(Comparator.comparingDouble(pos -> Math.hypot(pos.getX() - plan.course().destination().getX(),
                    pos.getZ() - plan.course().destination().getZ()))).orElse(null));
            if (plan.course().landing() == null) return fail(FailureCode.NO_OPTION, "no dry flat loaded landing point near destination");
            return new Running("landing point selected=" + plan.course().landing().toShortString());
        }
        var sensors = ctx.sensors();
        double distance = plan.distance(plan.course().landing());
        double height = sensors.y() - plan.course().landing().getY();
        double speed = plan.speed(sensors);
        if (!Double.isFinite(bestHeight)) bestHeight = height;
        if (height < bestHeight - 2 && ctx.progress(new ProgressEvidence(EvidenceKind.GOAL_BEST,
            bestHeight - height, "approach height decreased"))) bestHeight = height;
        if (distance <= 8 && height <= 6 && speed < 0.9) return Success.INSTANCE;
        if (distance < 28 && height > 12) {
            circle(ctx, plan.course().landing(), 24, speed > 2.2 ? 20 : 35);
        } else {
            double dx = plan.course().landing().getX() + 0.5 - sensors.x() - sensors.velocityX() * 4;
            double dz = plan.course().landing().getZ() + 0.5 - sensors.z() - sensors.velocityZ() * 4;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) Math.clamp(Math.toDegrees(Math.atan2(height - 4, Math.max(8, distance))), -25, 45);
            if (speed > 2.2) pitch -= 15;
            if (height < 8 && speed > 0.9) pitch = -25;
            if (!FlightTerrain.corridor(plan.world(), sensors, yaw, Math.max(8, speed * 12))) {
                yaw = FlightTerrain.heading(plan.world(), sensors, yaw);
                pitch = -15;
            }
            plan.outputs().look(ctx.owner(), FlightTerrain.rotation(sensors, yaw, pitch));
            plan.outputs().movement(ctx.owner(), new MovementIntent(false, false, false, false, false, false, false));
        }
        return new Running("approach distance=" + (int) distance + " height=" + (int) height + " rockets forbidden");
    }

    private void circle(TickContext ctx, BlockPos centre, double radius, float pitch) {
        var sensors = ctx.sensors();
        double dx = centre.getX() + 0.5 - sensors.x();
        double dz = centre.getZ() + 0.5 - sensors.z();
        float direct = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float yaw = direct + 90 - (float) Math.clamp((Math.hypot(dx, dz) - radius) * 2, -35, 35);
        yaw = FlightTerrain.heading(plan.world(), sensors, yaw);
        plan.outputs().look(ctx.owner(), FlightTerrain.rotation(sensors, yaw, pitch));
        plan.outputs().movement(ctx.owner(), new MovementIntent(false, false, false, false, false, false, false));
    }
}
