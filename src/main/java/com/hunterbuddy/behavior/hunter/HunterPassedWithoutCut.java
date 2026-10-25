package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.Locale;

public final class HunterPassedWithoutCut extends Action {
    private final HunterCheckContext check;
    private final HunterAirLeg leg;

    HunterPassedWithoutCut(HunterCheckContext check, HunterAirLeg leg) {
        super("passed-without-cut");
        this.check = check;
        this.leg = leg;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            check.route.runtime.log(report(ctx.sensors()));
            return fail(FailureCode.UNREACHABLE, "air crossing passed its target or stopped before cutting");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private String report(Sensors sensors) {
        HunterAirApproach approach = leg.approach();
        boolean safeToCut = HunterGroundBelow.safeToCut(check.route.world, sensors, check.route.settings.integer("lava-anchor-margin"));
        return String.format(Locale.ROOT, "PASSED_WITHOUT_CUT check=%s player=%.1f,%.1f,%.1f target=%s distance=%.1f lateral=%.1f gliding=%b safeToCut=%b stopped=%b",
            check.id, sensors.x(), sensors.y(), sensors.z(), HunterCellText.of(approach.point()), approach.distance(sensors),
            approach.lateral(sensors), sensors.gliding(), safeToCut, leg.watch().stopped());
    }
}
