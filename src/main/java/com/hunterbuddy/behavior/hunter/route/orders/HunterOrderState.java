package com.hunterbuddy.behavior.hunter.route.orders;

public enum HunterOrderState {
    ACCEPTED, WAITING, DONE, CROSSED, REFUSED, CANCELLED;

    public String label() { return name().toLowerCase(java.util.Locale.ROOT); }

    public boolean pending() { return this == ACCEPTED || this == WAITING || this == CROSSED; }
}
