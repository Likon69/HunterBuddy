package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.Outputs;

public final class HunterSwimUp extends Action {
    private final Outputs outputs;

    public HunterSwimUp(Outputs outputs) {
        super("swim-up");
        this.outputs = outputs;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        if (sensors.inWater() || sensors.submerged()) outputs.movement(ctx.owner(), HunterCentring.toward(HunterCentring.offset(sensors.x(), sensors.z()), sensors.yaw(), true));
        return new Running("swimming up while in the water");
    }
}
