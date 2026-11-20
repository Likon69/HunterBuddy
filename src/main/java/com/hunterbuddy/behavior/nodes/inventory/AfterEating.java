package com.hunterbuddy.behavior.nodes.inventory;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class AfterEating extends Decorator {
    public AfterEating(Node child) {
        super("wait-for-meal-before-hotbar-work", child);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return ctx.sensors().eating() ? new Running("waiting for the meal to finish before hotbar work") : child().execute(ctx);
    }
}
