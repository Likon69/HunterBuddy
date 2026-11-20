package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.flight.FlightTerrain;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.EnumSet;

public final class HunterBlockedFlightControl extends Action {
    private static final float HOLD_PITCH = -10;
    private final HunterRoute route;
    private Lease lease;

    public HunterBlockedFlightControl(HunterRoute route) {
        super("control-glide-without-native-pilot");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { activation().defer(() -> release(ctx)); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.flightRecovery().blockedFlightControlRequired(ctx.sensors(), route.movement().flightTarget())) {
                release(ctx);
                return new Running("no blocked flight to control");
            }
            if (!ctx.sensors().gliding() || route.outputs().ownElytra()) return new Running("flight already controlled or standing");
            EnumSet<Resource> free = EnumSet.of(Resource.MOVEMENT, Resource.LOOK);
            free.removeIf(resource -> ctx.leases().holder(resource).isPresent());
            if (free.isEmpty()) return new Running("air operation owns the flight controls");
            lease = ctx.leases().request(ctx.owner(), free).orElse(null);
            if (lease == null) return fail(FailureCode.LEASE_TIMEOUT, "flight safety controls unavailable");
            if (free.contains(Resource.LOOK)) {
                float yaw = FlightTerrain.heading(route.world(), ctx.sensors(), ctx.sensors().yaw());
                route.outputs().look(ctx.owner(), FlightTerrain.rotation(ctx.sensors(), yaw, HOLD_PITCH));
            }
            if (free.contains(Resource.MOVEMENT))
                route.outputs().movement(ctx.owner(), new MovementIntent(false, false, false, false, false, false, false));
            return new Running("controlling the glide while the route chooses its next destination");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    void release(TickContext ctx) {
        if (lease == null) return;
        ctx.leases().release(lease);
        lease = null;
    }
}
