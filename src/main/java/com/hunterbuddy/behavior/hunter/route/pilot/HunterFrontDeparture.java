package com.hunterbuddy.behavior.hunter.route.pilot;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

final class HunterFrontDeparture {
    private String departingFront;
    private final Set<String> leftFronts = new HashSet<>();

    String front() { return departingFront; }

    boolean active() { return departingFront != null; }

    boolean left(String id) { return leftFronts.contains(id); }

    void noteLeft(String id) { leftFronts.add(id); }

    void forgetLeft() { leftFronts.clear(); }

    void ended() { departingFront = null; }

    <T> T during(String left, Supplier<T> action) {
        departingFront = left;
        try { return action.get(); }
        finally { departingFront = null; }
    }
}
