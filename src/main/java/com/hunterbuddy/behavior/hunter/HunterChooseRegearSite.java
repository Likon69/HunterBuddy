package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseRegearSite extends Action {
    private final HunterRoute route;

    public HunterChooseRegearSite(HunterRoute route) {
        super("choose-regear-site");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            HunterRegearBox box = regear.box;
            if (!box.known()) return fail(FailureCode.UNREACHABLE, "no regear box to hold the service ender chest and the supply shulker");
            if (regear.service.pos != null && box.standingCells().contains(regear.service.pos)) return Success.INSTANCE;
            BlockPos feet = route.world.feet();
            List<BlockPos> free = box.standingCells().stream()
                .filter(cell -> !cell.equals(feet) && HunterRegearBox.empty(route.world, cell) && HunterRegearBox.empty(route.world, cell.up())
                    && HunterPortalSite.solid(route.world, cell.down()))
                .toList();
            if (free.size() < 2) return fail(FailureCode.UNREACHABLE, "fewer than two free box cells beside the bot for the service ender chest and the supply shulker");
            regear.service.pos = free.get(0).toImmutable();
            regear.shulkerPos = free.get(1).toImmutable();
            route.runtime.log("REGEAR_SITE service=" + regear.service.pos.toShortString() + " shulker=" + regear.shulkerPos.toShortString());
            regear.save(ctx, "site");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
