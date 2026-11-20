package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.BooleanSupplier;

final class HunterArrivals {
    private BooleanSupplier botCrossing = () -> false;
    private HunterDimension lastDimension;
    private HunterWorldSession.Landing arrival;

    void ignoreWhile(BooleanSupplier crossing) { botCrossing = crossing; }

    HunterWorldSession.Landing arrival() { return arrival; }

    void note(HunterDimension next, boolean connectionChanged, double x, double z) {
        boolean crossed = lastDimension != null && lastDimension != next && !connectionChanged;
        if (!crossed) arrival = null;
        else if (!botCrossing.getAsBoolean()) arrival = new HunterWorldSession.Landing(next, x, z);
        lastDimension = next;
    }
}
