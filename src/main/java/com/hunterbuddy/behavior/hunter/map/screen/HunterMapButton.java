package com.hunterbuddy.behavior.hunter.map.screen;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

record HunterMapButton(Supplier<String> label, BooleanSupplier on, Runnable action) {
    static final int HEIGHT = 18;
    static final int PADDING = 6;
}
