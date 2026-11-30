package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.RocketAction;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

final class HunterRocketPulse extends RocketAction {
    private final HunterRoute route;
    private final HunterAscentRun run;
    private final HunterSlotBorrow borrow;
    private final HunterRocketPush push = new HunterRocketPush();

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
        var player = route.world().client().player;
        if (player != null) push.observe(tick, player);
        run.notePush(push.boostTicks(), push.gapTicks());
        if (!HunterSlotBorrow.mayFire(ctx.sensors().gliding(), rocketDue(tick), route.outputs().mining().stopDue(), lookingStraightUp())) return new Running("holding the thrust");
        int duration = HunterSlotBorrow.nextDuration(route.world());
        HunterSlotBorrow.Outcome outcome = borrow.fire(ctx);
        run.noteRocketRefusal(borrow.refusal());
        if (outcome == HunterSlotBorrow.Outcome.REFUSED) return new Running("rocket supply refused");
        if (outcome == HunterSlotBorrow.Outcome.NOT_ACCEPTED) return new Running("rocket not accepted: tried again next tick");
        run.noteRocket(tick);
        push.noteFired(tick, duration);
        return new Running("holding the thrust");
    }

    private boolean lookingStraightUp() {
        var player = route.world().client().player;
        return player != null && HunterAscentLook.straightUp(player.getPitch());
    }

    private boolean rocketDue(long tick) {
        var client = route.world().client();
        return client.world != null && client.player != null && (!push.started() || push.due(tick, client.player));
    }
}
