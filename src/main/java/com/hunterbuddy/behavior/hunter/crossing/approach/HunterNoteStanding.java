package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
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
                    + " clicks=" + check.route().pendingCells().sentCount()
                    + " offset=" + Math.hypot(block.getX() - check.aim().target().getX(), block.getZ() - check.aim().target().getZ()));
                logged = true;
            }
            if (!ctx.sensors().onGround()) return new Running("waiting to stand after the crossing drop");
            BlockPos support = HunterGroundBelow.floorUnderfoot(check.route().world());
            if (!support.equals(block) && !HunterGroundBelow.dryFloorUnderfoot(check.route().world())) {
                return fail(FailureCode.UNREACHABLE, "touched down without safe support near the crossing anchor");
            }
            check.platform().standOn(support.toImmutable());
            check.route().ownPortals().platforms().note(HunterDimension.from(check.route().player().dimensionKey()), support);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
