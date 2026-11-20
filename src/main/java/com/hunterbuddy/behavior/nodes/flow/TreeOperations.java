package com.hunterbuddy.behavior.nodes.flow;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.function.BooleanSupplier;

public final class TreeOperations {
    private TreeOperations() {}

    public static Node unless(String fact, BooleanSupplier present, Node operation) {
        return new Selector(fact, guard(fact, present), operation).propagateFailures();
    }

    public static Node guard(String fact, BooleanSupplier present) {
        return new Guard(new Condition(fact, sensors -> present.getAsBoolean()), new Succeed());
    }
}
