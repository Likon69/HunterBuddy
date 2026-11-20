package com.hunterbuddy.behavior.nodes.logistics;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.LogisticsRoles;
import com.hunterbuddy.behavior.mc.logistics.LogisticsContext;
import com.hunterbuddy.behavior.mc.logistics.LogisticsSite;

public final class RetryLogisticsSite extends Decorator {
    private final LogisticsContext logistics;

    public RetryLogisticsSite(LogisticsContext logistics, Node child) {
        super("location-fallback", child);
        this.logistics = logistics;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (!(result instanceof Failure failure)) return result;
        if (failure.code() == FailureCode.REFUSED || failure.code() == FailureCode.BUDGET
            || failure.code() == FailureCode.MISSING_ITEM || failure.code() == FailureCode.NO_OPTION || logistics.facts.building != null
            || logistics.facts.site != null && logistics.equipment(LogisticsRoles.CHEST).placementRequested()) return failure;
        logistics.facts.site = null;
        logistics.facts.reusedShelter = false;
        logistics.facts.walls.clear();
        logistics.facts.wallItems.clear();
        logistics.facts.siteAttempts = Math.min(LogisticsSite.MAX_ATTEMPTS, logistics.facts.siteAttempts + 1);
        if (logistics.facts.siteAttempts == LogisticsSite.MAX_ATTEMPTS) {
            return fail(FailureCode.NO_OPTION, "all bounded shelter site attempts failed");
        }
        logistics.save(ctx, "another site or raised platform: " + failure.reason());
        child().resetMemory();
        return new Running("choosing another site inside the zone");
    }
}
