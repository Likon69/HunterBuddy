package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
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
            HunterRoute route = check.route;
            if (HunterDimension.from(route.player.dimensionKey()) != check.returnCrossing.from())
                return fail(FailureCode.NOT_CONFIRMED, "return crossing reached an unexpected dimension");
            if (!route.player.loadedRadiusOne()) return new Running("waiting for the return arrival to load");
            check.destination = check.returnArrival != null ? check.returnArrival : HunterCheckPoint.at(route.player.feet());
            check.destinationPortal = HunterPortalShape.nearby(route.world, check.returnCrossing.source().block());
            if (check.destinationPortal != null) HunterPortalFrames.rememberOwn(route, check.returnCrossing.from(), check.destinationPortal);
            route.completeReturn(check.returnCrossing);
            if (check.skipNode != null) {
                if (saving == null) saving = route.skipMemory.mark(check.skipNode, HunterNode.Skip.EXPLORED);
                if (saving == null || !saving.isDone()) return new Running("saving returned portal candidate");
                saving.join();
            }
            check.returned = true;
            check.result = HunterCheckRecord.classify(check.expected, check.destination, check.destinationPortal == null ? 0 : check.destinationPortal.corners());
            check.detail = "returned through crossing " + check.returnCrossing.id();
            ctx.progress("hunter returned crossing=" + check.returnCrossing.id());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
