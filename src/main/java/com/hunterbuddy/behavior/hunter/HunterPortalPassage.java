package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.trees.GroundTravel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterPortalPassage extends Composite {
    private final HunterCheckContext check;
    private final HunterDimension target;
    private Stage stage;
    private BlockPos exit;
    private boolean armed;

    public HunterPortalPassage(HunterCheckContext check, HunterDimension target) {
        super("hunter-armed-portal-passage", new Deferred("hunter-exit-portal-for-cooldown", () -> GroundTravel.withoutBreaking(outside(check, target), check.route.baritone, check.route.outputs)),
            new Deferred("hunter-walk-into-same-portal", () -> GroundTravel.withoutBreaking(shape(check, target).base(), check.route.baritone, check.route.outputs)));
        this.check = check; this.target = target;
    }

    @Override
    protected void onStart(TickContext ctx) {
        check.route.passage.clear(); armed = false;
        stage = target == HunterDimension.NETHER ? Stage.EXIT : Stage.ENTER;
        exit = target == HunterDimension.NETHER ? outside(check, target) : null;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        var route = check.route;
        if (route.passage.arrived()) {
            if (route.runtime.dimension() != target) return fail(FailureCode.NOT_CONFIRMED, "portal passage reached unexpected dimension");
            if (target == HunterDimension.NETHER && HunterCheckPoint.at(route.world.feet()).chebyshev(check.nether) > 16) {
                return fail(FailureCode.UNREACHABLE, "FAILED_RETURN: portal returned more than 16 Nether blocks from source");
            }
            if (target == HunterDimension.OVERWORLD) check.arrivedAt = System.currentTimeMillis();
            return Success.INSTANCE;
        }
        if (armed && !route.passage.armed()) return fail(FailureCode.TIMEOUT, "armed portal passage expired");
        if (stage == Stage.EXIT) {
            if (exit == null) return fail(FailureCode.UNREACHABLE, "no safe exit for portal cooldown");
            NodeResult result = children().getFirst().execute(ctx);
            if (!(result instanceof Success)) return result;
            stage = Stage.COOLDOWN;
        }
        if (stage == Stage.COOLDOWN) {
            if (route.world.client().player.hasPortalCooldown()) return new Running("waiting outside arrival portal for cooldown");
            stage = Stage.ENTER;
        }
        HunterPortalShape portal = shape(check, target);
        BlockPos feet = route.world.feet();
        boolean inside = HunterPortalShape.portal(route.world, feet) && portal.contains(feet);
        if (inside && !armed && route.passage.arm(target)) {
            armed = true;
            if (target == HunterDimension.OVERWORLD) {
                check.departedAt = System.currentTimeMillis();
                check.nether = new HunterCheckPoint(route.world.client().player.getX(), route.world.client().player.getY(), route.world.client().player.getZ());
                check.expected = check.nether.overworld();
                route.runtime.rememberPortal(HunterDimension.NETHER, new HunterPortal("check:" + check.id + ":source", portal.base().getX(), portal.base().getY(), portal.base().getZ(),
                    check.site == null ? HunterPortal.Source.OBSERVED : HunterPortal.Source.OWN, System.currentTimeMillis()));
            }
        }
        if (stage == Stage.WAIT) return new Running("waiting inside portal for dimension change");
        NodeResult result = children().get(1).execute(ctx);
        if (!(result instanceof Success)) return result;
        stage = Stage.WAIT;
        return new Running("waiting inside portal for dimension change");
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) { if (reason != ExitReason.COMPLETED) check.route.passage.clear(); }

    private static HunterPortalShape shape(HunterCheckContext check, HunterDimension target) { return target == HunterDimension.NETHER ? check.destinationPortal : check.sourcePortal; }

    private static BlockPos outside(HunterCheckContext check, HunterDimension target) {
        HunterPortalShape portal = shape(check, target);
        if (portal == null) return null;
        var world = check.route.world;
        Direction front = portal.along() == Direction.EAST ? Direction.NORTH : Direction.EAST;
        for (Direction direction : new Direction[] {front, front.getOpposite()}) for (int distance = 1; distance <= 3; distance++) {
            BlockPos pos = portal.base().offset(direction, distance);
            if (world.loaded(pos) && world.inBounds(pos.down()) && world.state(pos).isAir() && world.state(pos.up()).isAir()
                && world.state(pos.down()).isFullCube(world.client().world, pos.down()) && HunterPortalSite.dry(world, pos)) return pos;
        }
        return null;
    }

    private enum Stage { EXIT, COOLDOWN, ENTER, WAIT }
}
