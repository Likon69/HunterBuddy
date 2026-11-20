package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteTargetReached extends Action {
    private final HunterRoute route;

    public HunterNoteTargetReached(HunterRoute route) {
        super("note-search-target-reached");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSearchTarget reached = route.search().target();
            double heading = Math.atan2(reached.chunkZ() * 16.0 + 8 - route.player().z(), reached.chunkX() * 16.0 + 8 - route.player().x());
            String where = "center=" + reached.chunkX() + "," + reached.chunkZ();
            if (reached.kind() == HunterSearchTarget.Kind.ISLAND) {
                route.runtime().log("ISLAND_REACHED branch=" + reached.id() + " " + where);
                route.acquisition().reopenIsland(reached);
            } else {
                route.runtime().log("GROUP_REACHED group=" + reached.id() + " kind=" + reached.kind() + " trails=" + reached.members().size() + " " + where);
                route.acquisition().beginArrivalAcquisition(heading);
            }
            route.search().reject(reached);
            route.search().end(reached.kind() == HunterSearchTarget.Kind.ISLAND ? "ISLAND_REACHED" : "GROUP_REACHED");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
