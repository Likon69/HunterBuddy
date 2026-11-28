package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;

public enum HunterMapControlState {
    STOPPED("Stopped"), RUNNING("Running"), PAUSED("Paused"), LANDING("Landing…");

    private final String label;

    HunterMapControlState(String label) { this.label = label; }

    public static HunterMapControlState from(HunterBotStatus status) {
        return switch (status) {
            case OFF -> STOPPED;
            case RUNNING -> RUNNING;
            case PAUSED -> PAUSED;
            case LANDING -> LANDING;
        };
    }

    public String label() { return label; }
}
