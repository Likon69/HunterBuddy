package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteObsidianMissed extends Action {
    private final HunterRoute route;
    private final HunterRegearChest chest;

    public HunterNoteObsidianMissed(HunterRoute route, HunterRegearChest chest) {
        super("note-obsidian-missed");
        this.route = route;
        this.chest = chest;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            route.regear().releaseTool();
            route.runtime().log("REGEAR_OBSIDIAN_MISSED chest=" + chest.name() + " reason=" + route.runState().failure(ctx));
            route.regear().complete(ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
