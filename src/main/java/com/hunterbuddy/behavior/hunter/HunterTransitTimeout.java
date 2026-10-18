package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Decorator;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterTransitTimeout extends Decorator {
    private final HunterRoute route;
    private long remaining;

    public HunterTransitTimeout(HunterRoute route, Node child) { super("hunter-distance-based-transit-timeout", child); this.route = route; }

    @Override
    protected void onStart(TickContext ctx) {
        double blocks = route.next == null ? 0 : route.distance(route.next.target()) * 16;
        remaining = ticks(blocks, route.settings.decimal("transit-min-speed"), route.settings.integer("transit-margin-seconds"));
        route.runtime.log("TRANSIT_BUDGET blocks=" + blocks + " ticks=" + remaining);
    }

    public static long ticks(double blocks, double minimumSpeed, int marginSeconds) {
        return Math.max(1, (long) Math.ceil(20 * (blocks / minimumSpeed + marginSeconds)));
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (remaining-- <= 0) {
            child().halt(ctx, ExitReason.ABORTED);
            return fail(FailureCode.TIMEOUT, "distance based transit budget exhausted");
        }
        return child().execute(ctx);
    }
}
