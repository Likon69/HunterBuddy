package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearPortalExit;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFindPortalExit extends Action {
    private final HunterCheckContext check;
    private final HunterDimension target;

    public HunterFindPortalExit(HunterCheckContext check, HunterDimension target) { super("find-portal-exit"); this.check = check; this.target = target; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortalShape portal = check.portal(target);
            var world = check.route().world();
            if (check.platform().standing() && target == check.targetDimension()) {
                BlockPos pos = check.reused().stand() != null ? check.reused().stand()
                    : check.portalState().site().stand().offset(check.portalState().site().front().getOpposite());
                if (!world.loaded(pos) || !world.state(pos.down()).isFullCube(world.client().world, pos.down())
                    || !world.state(pos).isAir() || !world.state(pos.up()).isAir()) return fail(FailureCode.UNREACHABLE, "aerial portal exit is blocked");
                check.journey().noteExit(pos);
                return Success.INSTANCE;
            }
            Direction front = portal.along() == Direction.EAST ? Direction.NORTH : Direction.EAST;
            BlockPos exit = HunterRegearPortalExit.target(world.feet(), cell -> HunterRegearPortalExit.tenable(world, cell)
                && !HunterRegearPortalExit.contact(cell, pos -> HunterPortalShape.portal(world, pos)), ground -> true);
            if (exit == null) exit = HunterPortalExitCell.find(portal.base(), front, cell -> approachable(world, cell),
                cell -> (ctx.sensors().inWater() || ctx.sensors().submerged()) && supported(world, cell) && water(world, cell));
            if (exit != null) { check.journey().noteExit(exit); return Success.INSTANCE; }
            check.route().runtime().log("PORTAL_EXIT_REFUSED check=" + check.id() + " search=regear-exit-window");
            return fail(FailureCode.UNREACHABLE, "no safe exit for portal cooldown");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    static boolean approachable(WorldReader world, BlockPos cell) {
        return supported(world, cell) && HunterPortalSite.dry(world, cell) && world.state(cell).isAir() && world.state(cell.up()).isAir();
    }

    private static boolean supported(WorldReader world, BlockPos cell) {
        return world.inBounds(cell.down()) && world.inBounds(cell.up()) && world.loaded(cell.down()) && world.loaded(cell) && world.loaded(cell.up())
            && world.state(cell.down()).isFullCube(world.client().world, cell.down());
    }

    private static boolean water(WorldReader world, BlockPos cell) {
        return world.state(cell).getFluidState().isIn(FluidTags.WATER) && (world.state(cell.up()).isAir() || world.state(cell.up()).getFluidState().isIn(FluidTags.WATER))
            && world.state(cell).getCollisionShape(world.client().world, cell).isEmpty() && world.state(cell.up()).getCollisionShape(world.client().world, cell.up()).isEmpty();
    }
}
