package com.hunterbuddy.behavior.mc.inventory;

final class InventoryEpoch {
    private volatile long epoch;

    void advance() {
        epoch++;
    }

    long current() {
        return epoch;
    }
}
