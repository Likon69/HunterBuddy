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
    private final HunterSlotBorrow borrow;

    HunterRocketPulse(HunterRoute route, HunterAscentRun run) {
        super("held-thrust");
        this.route = route;
        this.run = run;
        this.borrow = new HunterSlotBorrow(route);
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        long tick = route.outputs().nativeTick();
        if (!HunterSlotBorrow.mayFire(ctx.sensors().gliding(), rocketDue(tick), route.outputs().mining().stopDue())) return new Running("holding the thrust");
        HunterSlotBorrow.Outcome outcome = borrow.fire(ctx);
        run.noteRocketRefusal(borrow.refusal());
        if (outcome == HunterSlotBorrow.Outcome.REFUSED) return new Running("rocket supply refused");
        if (outcome == HunterSlotBorrow.Outcome.NOT_ACCEPTED) return new Running("rocket not accepted: tried again next tick");
        run.noteRocket(tick);
        return new Running("holding the thrust");
    }

    private boolean rocketDue(long tick) {
        var client = route.world().client();
        return tick - run.lastRocketTick() >= HunterAscentCheck.ROCKET_SPACING_TICKS - HunterAscentCheck.ROCKET_OVERLAP_TICKS && client.world != null && client.player != null
            && java.util.stream.StreamSupport.stream(client.world.getEntities().spliterator(), false).noneMatch(entity -> entity instanceof FireworkRocketEntity rocket
                && ((FireworkRocketEntityAccessor) rocket).getShooter() == client.player && ((FireworkRocketEntityAccessor) rocket).getLifeTime() - ((FireworkRocketEntityAccessor) rocket).getLife() > HunterAscentCheck.ROCKET_OVERLAP_TICKS);
    }
}
