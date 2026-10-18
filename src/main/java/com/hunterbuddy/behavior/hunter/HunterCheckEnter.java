package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterCheckEnter extends Decorator {
    private final HunterCheckContext check;
    private boolean checked;

    public HunterCheckEnter(HunterCheckContext check) { super("hunter-check-enter", new HunterPortalPassage(check, HunterDimension.OVERWORLD)); this.check = check; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!checked) {
            HunterCheckPoint actual = HunterCheckPoint.at(check.sourcePortal.base());
            if (!check.route.runtime.checkAreaReady(actual)) return new Running("loading coverage around actual frame site");
            String refusal = check.route.runtime.playerCooldown() ? "recent player before portal entry"
                : HunterCheckCandidates.coverage(check.route, actual, check.sourcePortal);
            if (refusal != null) {
                check.route.runtime.log("CHECK_REFUSED node=" + check.node + " reason=" + refusal);
                check.route.runtime.grid(HunterDimension.NETHER).checkStats.refused++;
                return fail(FailureCode.REFUSED, refusal);
            }
            checked = true;
        }
        return child().execute(ctx);
    }
}
