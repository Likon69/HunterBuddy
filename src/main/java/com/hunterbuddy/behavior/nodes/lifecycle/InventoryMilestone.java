package com.hunterbuddy.behavior.nodes.lifecycle;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Consumer;

public final class InventoryMilestone extends Node {
    private final Consumer<TickContext> operation;

    public InventoryMilestone(String name, Consumer<TickContext> operation) {
        super(name);
        this.operation = operation;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        try {
            operation.accept(ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) {
            return fail(ex.code(), ex.getMessage());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            return fail(FailureCode.REFUSED, ex.getMessage());
        }
    }
}
