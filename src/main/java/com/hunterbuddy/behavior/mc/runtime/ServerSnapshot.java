package com.hunterbuddy.behavior.mc.runtime;

public record ServerSnapshot(long pickups, long setbacks, boolean hurtThisTick, int lastAttackerId) {
}
