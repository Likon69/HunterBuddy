package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.Selector;
import java.util.function.BooleanSupplier;

final class HunterTreeKit {
    private HunterTreeKit() {}

    static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }

    static Node fallback(String label, Node branch, Node leaf) {
        return new Selector("fallback(" + label + ")", new RecordFailure(HunterRoute.FAILURE, branch), leaf);
    }
}
