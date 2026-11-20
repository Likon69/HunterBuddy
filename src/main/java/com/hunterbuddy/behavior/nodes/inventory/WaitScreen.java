package com.hunterbuddy.behavior.nodes.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import java.util.Objects;

public final class WaitScreen extends Action {
    private final InventoryBridge inventory;

    public WaitScreen(InventoryBridge inventory) {
        super("wait-screen");
        this.inventory = Objects.requireNonNull(inventory);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        return inventory.ready() ? Success.INSTANCE : new Running("waiting for synchronized owned screen");
    }
}
