package com.hunterbuddy.behavior.hunter.flight.takeoff;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;

final class HunterRecordTakeoff extends Decorator {
    private final HunterTakeoffOwner owner;

    HunterRecordTakeoff(HunterTakeoffOwner owner, Node child) {
        super("record-takeoff", child);
        this.owner = owner;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Running) return result;
        owner.noteEnded(result instanceof Success, result instanceof Failure failure ? failure.reason() : "");
        return Success.INSTANCE;
    }
}
