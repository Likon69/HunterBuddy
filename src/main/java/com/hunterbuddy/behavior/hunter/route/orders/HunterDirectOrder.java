package com.hunterbuddy.behavior.hunter.route.orders;

final class HunterDirectOrder {
    private String id;
    private long cell;
    private String branch;

    boolean active() { return id != null; }

    String id() { return id; }

    long cell() { return cell; }

    String branch() { return branch; }

    void begin(String id, long cell, String branch) {
        this.id = id;
        this.cell = cell;
        this.branch = branch;
    }

    void clear() {
        id = null;
        branch = null;
    }
}
