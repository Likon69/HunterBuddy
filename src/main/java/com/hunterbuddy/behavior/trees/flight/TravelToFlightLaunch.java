package com.hunterbuddy.behavior.trees.flight;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.core.runtime.TreeValidator;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;

public final class TravelToFlightLaunch extends Node {
    private final FlightPlan plan;
    private final Key<BlockPos> chosen;
    private Node travel;

    public TravelToFlightLaunch(FlightPlan plan, Key<BlockPos> chosen) {
        super("baritone-to-flight-launch");
        this.plan = plan;
        this.chosen = chosen;
    }

    @Override
    protected void onStart(TickContext ctx) {
        BlockPos pos = ctx.bb().get(ctx.owner(), chosen).orElse(null);
        travel = GroundTravel.build(pos, 0, plan.baritone, plan.outputs);
        TreeValidator.validate(travel);
        TreeValidator.bind(travel, path() + "/ground-travel", ctx.owner(), hook());
    }

    @Override
    public List<Node> children() {
        return travel == null ? List.of() : List.of(travel);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return ctx.bb().get(ctx.owner(), chosen).isEmpty() ? fail(FailureCode.NO_OPTION, "no loaded launch point") : travel.execute(ctx);
    }
}
