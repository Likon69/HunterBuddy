package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.nodes.RecordFailure;
import com.hunterbuddy.behavior.nodes.Selector;
import com.hunterbuddy.behavior.nodes.Sequence;
import java.util.function.BooleanSupplier;

final class HunterTreeKit {
    static final int TICKS_PER_SECOND = 20;

    private HunterTreeKit() {}

    static int ticks(int seconds) { return seconds * TICKS_PER_SECOND; }

    static int stageTicks(HunterRoute route) { return ticks(route.settings.integer("portal-stage-seconds")); }

    static int regearTicks(HunterRoute route) { return ticks(route.settings.integer("regear-seconds")); }

    static Node guard(String name, BooleanSupplier fact, Node child) {
        return new Guard(new Condition(name, sensors -> fact.getAsBoolean()), child);
    }

    static Node fallback(String label, Node branch, Node leaf) {
        return new Selector("fallback(" + label + ")", new RecordFailure(HunterRoute.FAILURE, branch), leaf);
    }

    static Node checkFallback(String stage, Node branch, Node leaf) {
        return new Selector("fallback(" + stage + ")", new RecordFailure(HunterCheckContext.CHECK_FAILURE, branch), leaf);
    }

    static Node recoverThen(String name, Node recovery, Node next) {
        return new Sequence(name, recovery, next);
    }
}
