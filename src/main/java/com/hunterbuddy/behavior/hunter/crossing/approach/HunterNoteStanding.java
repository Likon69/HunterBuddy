package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import net.minecraft.util.math.BlockPos;

public final class HunterNoteStanding extends Action {
    private final HunterCheckContext check;
    private final Key<BlockPos> anchor;
    private boolean logged;

    public HunterNoteStanding(HunterCheckContext check, Key<BlockPos> anchor) { super("note-standing-on-anchor"); this.check = check; this.anchor = anchor; }

    @Override
    protected void onActionStart(TickContext ctx) { logged = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos block = ctx.bb().get(ctx.owner(), anchor).orElse(null);
            if (block == null) return fail(FailureCode.NO_OPTION, "crossing anchor is missing");
            check.drop().noteAnchor(block.toImmutable());
            if (!logged) {
                check.drop().log(check.route(), "PORTAL_STALL", "check=" + check.id() + " attempt=" + check.aim().attemptNumber(), block);
                check.route().runtime().log("PORTAL_PLATFORM check=" + check.id() + " pos=" + block.toShortString() + " attempt=" + check.aim().attemptNumber()
                    + " offset=" + Math.hypot(block.getX() - check.aim().target().getX(), block.getZ() - check.aim().target().getZ()));
                logged = true;
            }
            if (!ctx.sensors().onGround()) return new Running("waiting to stand after the crossing drop");
            BlockPos support = check.route().world().feet().down();
            if (!support.equals(block) && !HunterGroundBelow.dryFloorUnderfoot(check.route().world())) {
                return fail(FailureCode.UNREACHABLE, "touched down without safe support near the crossing anchor");
            }
            check.platform().standOn(support.toImmutable());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
