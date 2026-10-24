package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.BlockPos;

public final class HunterReadSeenPortal extends Action {
    private final HunterCheckContext check;

    public HunterReadSeenPortal(HunterCheckContext check) { super("read-seen-portal"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPortalShape shape = HunterPortalShape.nearby(check.route.world, HunterPortalGeometry.portalPoint(check.reused.portal()));
            if (shape == null) forgetGonePortal();
            else readPortal(shape, ctx.sensors());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void forgetGonePortal() {
        HunterPortal gone = check.reused.portal();
        check.route.failedPortals.add(HunterPortalGeometry.portalKey(check.originDimension, gone));
        check.route.runtime.log("PORTAL_GONE check=" + check.id + " portal=" + gone.id());
        check.flags.add("PORTAL_GONE");
        check.flags.remove("REUSED_SOURCE");
        check.reused.lose();
        check.aim.aimAt(new BlockPos(check.source.block().getX(), check.aim.flightY(), check.source.block().getZ()));
    }

    private void readPortal(HunterPortalShape shape, Sensors sensors) {
        BlockPos stand = HunterPortalGeometry.stand(shape, sensors.x(), sensors.z());
        check.reused.read(shape, stand, HunterPortalGeometry.normal(shape, sensors.x(), sensors.z()));
        var prediction = HunterDropPhysics.predict(check.route.world, sensors);
        check.aim.aimAtAgain(new BlockPos(stand.getX(), (int) Math.ceil(stand.getY() - 1 + prediction.fall()), stand.getZ()));
    }
}
