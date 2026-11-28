package com.hunterbuddy.behavior.hunter.map.controls;

public final class HunterMapSelectionClearing {
    private final Runnable selection;
    private final Runnable cancelOrders;

    public HunterMapSelectionClearing(Runnable selection, Runnable cancelOrders) {
        this.selection = selection;
        this.cancelOrders = cancelOrders;
    }

    public void forgetOnly() { selection.run(); }

    public void clearAndCancel() {
        selection.run();
        cancelOrders.run();
    }
}
