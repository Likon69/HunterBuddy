package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalFrames;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.concurrent.CompletableFuture;

public final class HunterCompleteReturn extends Action {
    private final HunterCheckContext check;
    private CompletableFuture<Void> saving;

    public HunterCompleteReturn(HunterCheckContext check) { super("complete-return-crossing"); this.check = check; }

    @Override
    protected void onActionStart(TickContext ctx) { saving = null; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRoute route = check.route();
            if (HunterDimension.from(route.player().dimensionKey()) != check.returnCrossing().from())
                return fail(FailureCode.NOT_CONFIRMED, "return crossing reached an unexpected dimension");
            if (!route.player().loadedRadiusOne()) return new Running("waiting for the return arrival to load");
            check.locateReturn(route);
            HunterPortalShape exit = HunterPortalShape.nearby(route.world(), route.world().feet());
            HunterPortalFrames.rememberReturn(route, check.returnCrossing().from(), check.portalState().destinationPortal(), exit, exit == null ? null : check.classifyReturn(exit), check.returnCrossing().id());
            route.sessionKeeper().completeReturn(check.returnCrossing());
            if (check.skipNode() != null) {
                if (saving == null) saving = route.sessionKeeper().markSkip(check.skipNode(), HunterNode.Skip.EXPLORED);
                if (saving == null || !saving.isDone()) return new Running("saving returned portal candidate");
                saving.join();
            }
            check.confirmReturn();
            ctx.progress("hunter returned crossing=" + check.returnCrossing().id());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
