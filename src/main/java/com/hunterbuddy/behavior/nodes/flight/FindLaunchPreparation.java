package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

public final class FindLaunchPreparation extends Action {
    public enum Mode { PILLAR, THROUGH, CLEAR }

    private final FlightPlan plan;
    private final Key<BlockPos> point;
    private final Key<Integer> height;
    private final Mode mode;
    private final ArrayDeque<BlockPos> candidates = new ArrayDeque<>();

    public FindLaunchPreparation(FlightPlan plan, Key<BlockPos> point, Key<Integer> height, Mode mode) {
        super(switch (mode) {
            case PILLAR -> "find-supported-pillar-launch";
            case THROUGH -> "find-supported-pillar-through-launch";
            case CLEAR -> "find-authorized-launch-clearance";
        });
        this.plan = plan;
        this.point = point;
        this.height = height;
        this.mode = mode;
        limit(2400);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        candidates.clear();
        BlockPos origin = plan.world().feet();
        candidates.add(origin);
        for (int radius = 1; radius <= 96; radius++) {
            for (int side = -radius; side <= radius; side++) {
                candidates.add(origin.offset(side, 0, -radius));
                candidates.add(origin.offset(side, 0, radius));
                if (Math.abs(side) < radius) {
                    candidates.add(origin.offset(-radius, 0, side));
                    candidates.add(origin.offset(radius, 0, side));
                }
            }
        }
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!ctx.sensors().onGround()) return fail(FailureCode.NOT_CONFIRMED, "launch preparation requires ground support");
        if (mode != Mode.CLEAR && ConsumablePolicy.pillarBlocks(plan.world(), plan.baritone()) == 0) {
            return fail(FailureCode.NO_OPTION, "no disposable pillar blocks above their reserve");
        }
        for (int work = 0; work < 256 && !candidates.isEmpty(); work++) {
            BlockPos column = candidates.removeFirst();
            if (!plan.world().loaded(column)) continue;
            BlockPos feet = column.equals(plan.world().feet()) ? column : plan.world().surface(column.getX(), column.getZ());
            if (feet == null || !plan.world().inBounds(feet.above(6)) || !plan.world().loaded(feet)
                || !FlightTerrain.launchSupport(plan.world(), feet.below())
                || !MineGeometry.clear(plan.world(), feet) || !MineGeometry.clear(plan.world(), feet.above())
                || !plan.world().state(feet).getFluidState().isEmpty()
                || !plan.world().state(feet.above()).getFluidState().isEmpty() || MineGeometry.lavaAdjacent(plan.world(), feet)) continue;
            int rise = switch (mode) {
                case PILLAR -> pillarHeight(feet);
                case THROUGH -> throughHeight(feet);
                case CLEAR -> clearable(feet) ? 0 : -1;
            };
            if (rise < 0) continue;
            ctx.bb().set(ctx.owner(), point, feet);
            ctx.bb().set(ctx.owner(), height, feet.getY() + rise);
            return Success.INSTANCE;
        }
        return candidates.isEmpty() ? fail(FailureCode.NO_OPTION, "no safe loaded launch preparation within 96 blocks")
            : new Running("checking nearby supported launch preparation columns");
    }

    private int pillarHeight(BlockPos feet) {
        int available = ConsumablePolicy.pillarBlocks(plan.world(), plan.baritone());
        for (int rise = 1; rise <= Math.min(24, available); rise++) {
            for (int y = 2; y <= rise + 6; y++) {
                BlockPos head = feet.above(y);
                if (!plan.world().inBounds(head) || !plan.world().loaded(head) || !plan.world().state(head).isAir()) return -1;
            }
            if (!plan.attempts().takeoffFailed(feet.above(rise))) return rise;
        }
        return -1;
    }

    private int throughHeight(BlockPos feet) {
        var rule = plan.outputs().mining().breakRule();
        if (rule == null || !rule.test(feet)) return -1;
        int available = ConsumablePolicy.pillarBlocks(plan.world(), plan.baritone());
        for (int rise = 1; rise <= Math.min(24, available); rise++) {
            BlockPos head = feet.above(rise + 1);
            if (!plan.world().inBounds(head) || !plan.world().loaded(head) || !plan.world().state(head).getFluidState().isEmpty()) return -1;
            if (!plan.world().state(head).isAir() && !canClearThrough(plan, feet, head)) return -1;
            BlockPos arrival = feet.above(rise);
            if (!plan.attempts().takeoffFailed(arrival) && throughSpace(arrival)) return rise;
        }
        return -1;
    }

    private boolean throughSpace(BlockPos arrival) {
        boolean ceiling = plan.world().client().level.dimensionType().hasCeiling() && arrival.getY() < 128;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos column = arrival.offset(dx, 0, dz);
                if (!plan.world().inBounds(column) || !plan.world().loaded(column)) return false;
                boolean pillarColumn = dx == 0 && dz == 0;
                if (ceiling) {
                    for (int y = pillarColumn ? 2 : 0; y < 6; y++) {
                        BlockPos head = column.above(y);
                        if (!plan.world().inBounds(head) || !plan.world().state(head).isAir()) return false;
                    }
                } else {
                    Heightmap.Types map = pillarColumn ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.MOTION_BLOCKING;
                    int limit = arrival.getY() + (pillarColumn ? 2 : 0);
                    if (plan.world().client().level.getHeight(map, column.getX(), column.getZ()) > limit) return false;
                }
            }
        }
        return true;
    }

    static boolean canClearThrough(FlightPlan plan, BlockPos feet, BlockPos point) {
        if (!plan.world().inBounds(point) || !plan.world().loaded(point) || !plan.world().state(point).getFluidState().isEmpty()) return false;
        var rule = plan.outputs().mining().breakRule();
        return rule != null && rule.test(feet) && rule.test(point) && plan.world().hardness(point) >= 0
            && plan.world().client().level.getBlockEntity(point) == null && !plan.outputs().mining().protectedBlock(point)
            && !MineGeometry.lavaAdjacent(plan.world(), point) && !MineGeometry.fallingAbove(plan.world(), point);
    }

    private boolean clearable(BlockPos feet) {
        var rule = plan.outputs().mining().breakRule();
        if (rule == null || !rule.test(feet) || plan.attempts().takeoffFailed(feet)) return false;
        for (int y = 2; y <= 6; y++) {
            BlockPos head = feet.above(y);
            if (!plan.world().inBounds(head) || !plan.world().loaded(head) || !rule.test(head)
                || MineGeometry.lavaAdjacent(plan.world(), head) || MineGeometry.fallingAbove(plan.world(), head)) return false;
            if (!plan.world().state(head).isAir() && (plan.world().hardness(head) < 0
                || plan.world().client().level.getBlockEntity(head) != null || plan.outputs().mining().protectedBlock(head))) return false;
        }
        return true;
    }
}
