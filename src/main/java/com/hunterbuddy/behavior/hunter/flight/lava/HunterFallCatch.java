package com.hunterbuddy.behavior.hunter.flight.lava;

import java.util.OptionalDouble;

public final class HunterFallCatch {
    public static final double SAFE_FALL_DISTANCE = 3.0;

    private HunterFallCatch() {}

    static boolean fastFallOverLava(double velocityY, OptionalDouble lavaGap, double minSpeed, double minGap) {
        return velocityY < -minSpeed && lavaGap.isPresent() && lavaGap.getAsDouble() > minGap;
    }

    public static double landingDamage(double fallDistance, double remainingFall) {
        return fallDistance + remainingFall - SAFE_FALL_DISTANCE;
    }

    static boolean cushionWanted(boolean fireResistant, double landingDamage, double health, int healthMargin) {
        return fireResistant && landingDamage >= health - healthMargin;
    }
}
