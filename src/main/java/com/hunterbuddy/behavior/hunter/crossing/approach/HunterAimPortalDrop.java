package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.OptionalInt;
import net.minecraft.util.math.BlockPos;

public final class HunterAimPortalDrop extends Action {
    private final HunterCheckContext check;
    private BlockPos lavaFor;
    private boolean scanned;
    private OptionalInt lava = OptionalInt.empty();

    public HunterAimPortalDrop(HunterCheckContext check) { super("aim-portal-from-predicted-drop"); this.check = check; limit(Integer.MAX_VALUE); }

    private void raiseAboveLava(BlockPos target, Sensors sensors) {
        var world = check.route().world();
        if (!target.equals(lavaFor) || !scanned) {
            lava = HunterGroundBelow.lavaSurface(world, target);
            scanned = world.loaded(target);
            lavaFor = target;
        }
        int margin = check.route().settings().integer("lava-anchor-margin");
        double fall = HunterDropPhysics.predict(sensors).fall();
        int raised = HunterGroundBelow.raisedAltitude(target.getY(), lava, margin, fall);
        if (check.originDimension() == HunterDimension.NETHER) raised = Math.min(raised, Math.max(target.getY(), HunterChooseCrossingTarget.NETHER_MAX_Y));
        if (raised <= target.getY()) return;
        check.route().runtime().log("CROSSING_ALTITUDE_RAISED check=" + check.id() + " from=" + target.getY() + " to=" + raised + " lavaY=" + lava.getAsInt()
            + " margin=" + margin + " predictedFall=" + String.format(java.util.Locale.ROOT, "%.1f", fall));
        check.aim().adjustAltitude(new BlockPos(target.getX(), raised, target.getZ()));
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.reused().shape() != null) {
                var prediction = HunterDropPhysics.predict(ctx.sensors());
                BlockPos stand = check.reused().stand();
                check.aim().adjustAltitude(new BlockPos(stand.getX(), (int) Math.ceil(stand.getY() - 1 + prediction.fall()), stand.getZ()));
            } else if (check.aim().target() != null) raiseAboveLava(check.aim().target(), ctx.sensors());
            return new Running("updating portal altitude from the anchor prediction");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
