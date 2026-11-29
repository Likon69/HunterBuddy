package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.math.BlockPos;

public final class HunterNoteTargetRecheck extends Action {
    private final HunterCheckContext check;
    private final HunterAirApproach approach;

    public HunterNoteTargetRecheck(HunterCheckContext check, HunterAirApproach approach) {
        super("note-target-recheck-once-loaded");
        this.check = check;
        this.approach = approach;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos target = check.aim().target();
            var world = check.route().world();
            if (target != null && world.loaded(target) && check.aim().takeUnloadedChoice()) recheck(target, ctx.sensors());
            return new Running("rechecking a goal chosen on an unloaded column once it is loaded");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void recheck(BlockPos target, Sensors sensors) {
        var world = check.route().world();
        int margin = check.route().settings().integer("lava-anchor-margin");
        if (!HunterGroundBelow.lavaUnder(world, target)) {
            check.route().runtime().log("CROSSING_TARGET_RECHECK check=" + check.id() + " attempt=" + check.aim().attemptNumber() + " floor="
                + HunterGroundBelow.floorKind(world, target) + " block=" + HunterGroundBelow.floorBlock(world, target) + " heightBefore=" + target.getY() + " heightAfter=" + target.getY());
            return;
        }
        var grid = check.route().runtime().regions().grid(check.originDimension());
        var targets = new HunterCrossingTargets(grid, check.originDimension(), check.route().navigation().trailChunks(), world, check.inPlace());
        BlockPos dry = targets.shiftTarget(check.journey().source().block(), check.aim().tried(), check.aim().arrivalHeading(), check.aim().flightY(),
            List.of(point -> HunterGroundBelow.drySolidAt(world, point)));
        if (dry == null) {
            int raised = HunterGroundBelow.raisedAltitude(target.getY(), HunterGroundBelow.lavaSurface(world, target), margin, HunterDropPhysics.predict(sensors).fall());
            if (check.originDimension() == HunterDimension.NETHER) raised = Math.min(raised, Math.max(target.getY(), HunterChooseCrossingTarget.NETHER_MAX_Y));
            if (raised > target.getY()) check.aim().adjustAltitude(new BlockPos(target.getX(), raised, target.getZ()));
            check.route().runtime().log("CROSSING_TARGET_KEPT check=" + check.id() + " attempt=" + check.aim().attemptNumber() + " reason=no-dry-solid-in-shift-radius heightBefore="
                + target.getY() + " heightAfter=" + Math.max(raised, target.getY()));
            return;
        }
        check.aim().aimAtAgain(dry);
        approach.reset();
        approach.aim(sensors);
        check.route().runtime().log(String.format(Locale.ROOT, "CROSSING_TARGET_RECHOSEN check=%s attempt=%d reason=lava-under-the-loaded-goal shiftBlocks=%d,%d floor=%s block=%s heightBefore=%d heightAfter=%d",
            check.id(), check.aim().attemptNumber(), dry.getX() - target.getX(), dry.getZ() - target.getZ(), HunterGroundBelow.floorKind(world, dry),
            HunterGroundBelow.floorBlock(world, dry), target.getY(), dry.getY()));
    }
}
