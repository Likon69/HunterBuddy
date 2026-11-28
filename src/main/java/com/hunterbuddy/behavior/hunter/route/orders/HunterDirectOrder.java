package com.hunterbuddy.behavior.hunter.route.orders;

final class HunterDirectOrder {
    enum Phase { FLYING, LANDING }

    private String id;
    private long cell;
    private String branch;
    private Phase phase = Phase.FLYING;
    private int farArrivals;

    boolean active() { return id != null; }

    String id() { return id; }

    long cell() { return cell; }

    String branch() { return branch; }

    boolean landing() { return phase == Phase.LANDING; }

    void beginLanding() { phase = Phase.LANDING; }

    int noteFarArrival() { return ++farArrivals; }

    void begin(String id, long cell, String branch) {
        this.id = id;
        this.cell = cell;
        this.branch = branch;
        phase = Phase.FLYING;
        farArrivals = 0;
    }

    void clear() {
        id = null;
        branch = null;
        phase = Phase.FLYING;
        farArrivals = 0;
    }
}
