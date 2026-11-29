package com.hunterbuddy.behavior.hunter.map.screen;

final class HunterMapPointsAccess {
    private HunterMapPointsAccess() {}

    static boolean editable(boolean showsThePlayersDimension, boolean localSelection, boolean lineHere, boolean lineThere) {
        return showsThePlayersDimension && localSelection || lineHere || lineThere;
    }
}
