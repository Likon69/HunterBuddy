package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class ConfirmMiningPickup extends Decorator {
    private final MineSiteContext mine;

    public ConfirmMiningPickup(MineSiteContext mine, Node child) {
        super("finish-pickup-on-exact-inventory-receipt", child);
        this.mine = mine;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return mine.work().receipt().collected() ? Success.INSTANCE : child().execute(ctx);
    }
}
