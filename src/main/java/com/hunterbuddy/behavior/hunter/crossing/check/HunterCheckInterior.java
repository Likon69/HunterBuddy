package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterCellText;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;

public final class HunterCheckInterior extends Action {
    private final HunterCheckContext check;

    public HunterCheckInterior(HunterCheckContext check) {
        super("check-frame-interior");
        this.check = check;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            List<BlockPos> blocked = check.portalState().site().blockedInterior(check.route().world());
            if (blocked.isEmpty()) return Success.INSTANCE;
            check.route().runtime().log("PORTAL_INTERIOR_BLOCKED check=" + check.id() + " cells=" + describe(blocked));
            return fail(FailureCode.NO_OPTION, "portal interior is blocked");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private String describe(List<BlockPos> blocked) {
        return blocked.stream().map(pos -> HunterCellText.of(pos) + "=" + BuiltInRegistries.BLOCK.getKey(check.route().world().state(pos).getBlock()))
            .collect(Collectors.joining(", ", "[", "]"));
    }
}
