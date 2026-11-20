package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Consumer;

final class HunterLogFailedStep extends Decorator {
    private final String step;
    private final Consumer<String> log;

    HunterLogFailedStep(String step, Node child, Consumer<String> log) {
        super("log-failed-step(" + step + ")", child);
        this.step = step;
        this.log = log;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (result instanceof Failure failure) log.accept("LAVA_EXIT_STEP_FAILED step=" + step + " reason=" + failure.code() + ": " + failure.reason());
        return result;
    }
}
