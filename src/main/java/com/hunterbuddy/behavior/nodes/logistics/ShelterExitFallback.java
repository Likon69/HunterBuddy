package com.hunterbuddy.behavior.nodes.logistics;

import com.hunterbuddy.behavior.core.runtime.Composite;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;

public final class ShelterExitFallback extends Composite {
    private final LogisticsContext logistics;

    public ShelterExitFallback(LogisticsContext logistics, Node top, Node ground) {
        super("shelter-top-exit-with-ground-fallback", top, ground);
        this.logistics = logistics;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (logistics.facts.exitTop) {
            NodeResult result = children().getFirst().execute(ctx);
            if (!(result instanceof Failure failure) || failure.code() == FailureCode.MISSION_STOP) return result;
            logistics.facts.exitTop = false;
            logistics.facts.groundExitRequired = true;
            logistics.save(ctx, "top shelter exit failed; ground exit selected: " + failure.reason());
        }
        return children().get(1).execute(ctx);
    }
}
