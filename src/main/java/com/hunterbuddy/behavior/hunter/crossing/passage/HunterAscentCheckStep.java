package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.util.Rockets;

final class HunterAscentCheckStep extends Action {
    private final HunterRoute route;
    private final HunterAscentRun run;

    HunterAscentCheckStep(HunterRoute route, HunterAscentRun run) {
        super("check-rocket-ascent");
        this.route = route;
        this.run = run;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterAscentColumn.Reading column = HunterAscentColumn.read(route.world());
        String refusal = HunterAscentCheck.refusal(route, ctx.sensors(), column, run.handoffBlocks());
        if (refusal != null) {
            run.fail(refusal);
            return fail(FailureCode.NO_OPTION, refusal);
        }
        run.begin(route.world(), column, route.outputs().nativeTick());
        run.noteCheck("sky=" + column.skyBlocks() + " solid=" + column.solidBlocks() + " rockets=" + route.world().countMatching(Rockets::isPlain)
            + " needed=" + HunterAscentCheck.rocketsNeeded(column, HunterAscentCheck.PICKAXE_STONE_BREAK_TICKS, run.handoffBlocks(), HunterRocketPush.expectedTicks(HunterRocketPush.duration(route.world()))) + " falling=" + column.falling()
            + " water=" + column.water());
        return Success.INSTANCE;
    }
}
