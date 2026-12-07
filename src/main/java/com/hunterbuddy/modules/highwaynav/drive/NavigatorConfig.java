package com.hunterbuddy.modules.highwaynav.drive;

public record NavigatorConfig(double approachRadius, double arriveRadius, int settleTicks, int stuckTicks, int walkTimeoutTicks) {}
