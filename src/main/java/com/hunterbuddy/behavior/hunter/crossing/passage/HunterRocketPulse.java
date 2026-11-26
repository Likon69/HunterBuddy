package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.RocketAction;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.modules.mixin.accessors.FireworkRocketEntityAccessor;
import net.minecraft.entity.projectile.FireworkRocketEntity;

final class HunterRocketPulse extends RocketAction {
    private final HunterRoute route;
    private final HunterAscentRun run;

    HunterRocketPulse(HunterRoute route, HunterAscentRun run) {
        super("held-thrust");
        this.route = route;
        this.run = run;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        long tick = route.outputs().nativeTick();
        if (run.blockedAbove(route.world()) || !rocketDue(tick)) return new Running("holding the thrust");
        FailureCode refusal = route.outputs().flight().swappedRocketRefusal();
        if (refusal != null) {
            run.fail("rocket-refused " + refusal);
            return Success.INSTANCE;
        }
        if (!route.outputs().flight().rocketBySlotSwap(ctx)) {
            run.fail("rocket-not-accepted");
            return Success.INSTANCE;
        }
        run.noteRocket(tick);
        return new Running("holding the thrust");
    }

    private boolean rocketDue(long tick) {
        var client = route.world().client();
        return tick - run.lastRocketTick() >= HunterAscentCheck.ROCKET_SPACING_TICKS && client.world != null && client.player != null
            && java.util.stream.StreamSupport.stream(client.world.getEntities().spliterator(), false).noneMatch(entity -> entity instanceof FireworkRocketEntity rocket
                && ((FireworkRocketEntityAccessor) rocket).getShooter() == client.player && ((FireworkRocketEntityAccessor) rocket).getLife() < ((FireworkRocketEntityAccessor) rocket).getLifeTime());
    }
}
