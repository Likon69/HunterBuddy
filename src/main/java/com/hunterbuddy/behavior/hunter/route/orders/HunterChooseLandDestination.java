package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseLandDestination extends Action {
    private static final Key<BlockPos> DESTINATION = new Key<>("hunter-land-destination", BlockPos.class, Scope.OWNER, false);
    private final HunterRoute route;
    private final HunterLandingSite site;

    public HunterChooseLandDestination(HunterRoute route, HunterLandingSite site) {
        super("choose-land-destination");
        this.route = route;
        this.site = site;
    }

    public static Key<BlockPos> destinationKey() { return DESTINATION; }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        BlockPos floor = site.floor();
        if (floor == null) return fail(FailureCode.NO_OPTION, "no dry landing floor known");
        ctx.bb().set(ctx.owner(), DESTINATION, floor);
        if (site.announceFlight()) route.runtime().log("LAND_ORDER state=flying destination=floor");
        return Success.INSTANCE;
    }
}
