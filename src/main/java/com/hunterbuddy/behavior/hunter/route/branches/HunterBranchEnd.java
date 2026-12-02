package com.hunterbuddy.behavior.hunter.route.branches;

import java.util.function.UnaryOperator;

public record HunterBranchEnd(String branch, Long cap, String portal, HunterEndPlace place, UnaryOperator<String> continuedFrom) {
    public String tipReason() {
        if (place == HunterEndPlace.NONE) return "lost-trail";
        return portal == null ? "no-portal-at-tip" : "portal-at-tip-not-used";
    }
}
