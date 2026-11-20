package com.hunterbuddy.behavior.hunter.trail.navigation;

public record HunterFrontier(String id, String node, String segment, long target, double heading,
                             double priority, long discoveredAt) {
}
