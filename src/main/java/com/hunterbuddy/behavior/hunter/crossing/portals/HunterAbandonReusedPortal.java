package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.nodes.recovery.RecordFailure;
import net.minecraft.util.math.BlockPos;

public final class HunterAbandonReusedPortal extends Action {
    private final HunterCheckContext check;
    private final HunterPortalApproach approach;

    public HunterAbandonReusedPortal(HunterCheckContext check, HunterPortalApproach approach) {
        super("abandon-unreachable-reused-portal");
        this.check = check;
        this.approach = approach;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            String reason = approach.why();
            HunterPortal portal = check.reused().portal();
            check.route().skipMemory().noteFailedPortal(HunterPortalGeometry.portalKey(check.originDimension(), portal));
            check.route().runtime().log("PORTAL_UNREACHABLE id=" + portal.id() + " reason=" + reason + " attempts=" + approach.attempt()
                + " obsidianPlaced=" + approach.obsidianPlaced(check.route().player().obsidian()));
            check.outcome().addFlag("PORTAL_UNREACHABLE");
            check.outcome().removeFlag("REUSED_SOURCE");
            check.route().runtime().log(unreachableState(ctx));
            check.reused().lose();
            check.abort("PORTAL_UNREACHABLE: " + reason, HunterCheckRecord.Result.ABORTED);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private static String cause(TickContext ctx) {
        Failure failure = RecordFailure.recorded(ctx, HunterReusedPortalTree.landingFailureKey());
        return failure == null ? "?" : failure.code() + ": " + failure.reason();
    }

    private String unreachableState(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        BlockPos stand = check.reused().stand();
        String offset = "dx=? dy=? dz=? dist=?";
        if (stand != null) {
            int dx = sensors.feetX() - stand.getX();
            int dz = sensors.feetZ() - stand.getZ();
            offset = "dx=" + dx + " dy=" + (sensors.feetY() - stand.getY()) + " dz=" + dz + " dist=" + Math.round(Math.hypot(dx, dz));
        }
        return "PORTAL_UNREACHABLE_STATE inside=" + check.insideReusedPortal()
            + " ticks=" + check.reused().approachTicks(check.route().runState().clockTick()) + "/" + HunterReusedPortalTree.REACH_TICKS
            + " onGround=" + sensors.onGround() + " gliding=" + sensors.gliding() + " " + offset + " step=" + check.stages().current()
            + " cause=" + cause(ctx);
    }
}
