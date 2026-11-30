package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public final class HunterAdoptGroundSupport extends Action {
    private final HunterCheckContext check;
    private boolean adopted;

    public HunterAdoptGroundSupport(HunterCheckContext check) {
        super("adopt-the-ground-support");
        this.check = check;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (adopted) return Success.INSTANCE;
        BlockPos platform = check.platform().cell();
        if (platform == null || HunterHoldOnSupport.onSupport(check) || !ctx.sensors().onGround() || !HunterGroundBelow.dryFloorUnderfoot(check.route().world())) return new Running("waiting to touch down on a safe floor beside the platform");
        BlockPos support = check.route().world().feet().down().toImmutable();
        check.route().runtime().log("PLATFORM_SUPPORT_ADOPTED check=" + check.id() + " from=" + platform.toShortString() + " to=" + support.toShortString());
        check.platform().standOn(support);
        adopted = true;
        check.route().ownPortals().platforms().note(HunterDimension.from(check.route().player().dimensionKey()), support);
        return Success.INSTANCE;
    }
}
