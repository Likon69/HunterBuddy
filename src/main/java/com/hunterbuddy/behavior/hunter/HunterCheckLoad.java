package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterCheckLoad extends Node {
    private final HunterCheckContext check;

    public HunterCheckLoad(HunterCheckContext check) { super("hunter-check-destination-load"); this.check = check; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        var route = check.route;
        if (!route.world.available() || route.runtime.dimension() != HunterDimension.OVERWORLD || !route.world.loadedRadiusOne()) {
            return new Running("waiting for destination world and surrounding chunks");
        }
        if (!route.runtime.loadAt(route.x(), route.z())) return new Running("waiting for destination regional memory");
        HunterCell cell = route.runtime.grid().cell(route.x(), route.z());
        return cell != null && cell.seenAt() >= check.departedAt && System.currentTimeMillis() - check.arrivedAt >= 500
            ? Success.INSTANCE : new Running("waiting for received destination chunk classification");
    }
}
