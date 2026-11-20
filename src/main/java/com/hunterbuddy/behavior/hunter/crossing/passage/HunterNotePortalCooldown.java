package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNotePortalCooldown extends Action {
    private final HunterCheckContext check;

    public HunterNotePortalCooldown(HunterCheckContext check) { super("note-portal-cooldown-wait"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        check.route().runtime().log("PORTAL_COOLDOWN_WAIT feet=" + check.route().world().feet()
            + " boxContact=" + check.portalContact() + " cooldown=" + check.route().world().client().player.getPortalCooldown());
        return Success.INSTANCE;
    }
}
