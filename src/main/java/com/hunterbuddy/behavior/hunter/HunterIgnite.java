package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import net.minecraft.util.math.Direction;

public final class HunterIgnite extends Node {
    private final HunterCheckContext check;

    public HunterIgnite(HunterCheckContext check) { super("hunter-use-flint-until-portal-confirmed"); this.check = check; }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = check.route.outputs.placement().ignite(ctx, check.site.origin(), Direction.UP);
        if (!(result instanceof Success)) return result;
        HunterPortalShape shape = HunterPortalShape.read(check.route.world, check.site.origin().up());
        if (shape == null) return new Running("waiting for confirmed nether portal interior");
        check.sourcePortal = shape;
        return Success.INSTANCE;
    }
}
