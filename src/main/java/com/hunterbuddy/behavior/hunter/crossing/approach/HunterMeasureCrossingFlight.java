package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirAnchorTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import java.util.Locale;

public final class HunterMeasureCrossingFlight extends Action {
    private final HunterCheckContext check;
    private double peakY;
    private double lowY;
    private float pitchAtLow;
    private Boolean lastCutAllowed;
    private long lastFlipTick;
    private String lastTerms;

    public HunterMeasureCrossingFlight(HunterCheckContext check) {
        super("measure-crossing-flight");
        this.check = check;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        peakY = ctx.sensors().y();
        lowY = peakY;
        pitchAtLow = ctx.sensors().pitch();
        lastCutAllowed = null;
        lastTerms = null;
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { if (check.route().settings().crossingMeasureLog()) noteDescent(ctx.sensors()); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.route().settings().crossingMeasureLog()) {
                measureDescent(ctx.sensors());
                measureCutFlip(ctx.sensors());
                measureCutTerms(ctx.sensors());
            }
            return new Running("measuring the crossing flight");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void measureDescent(Sensors sensors) {
        if (sensors.y() > peakY) {
            noteDescent(sensors);
            peakY = sensors.y();
            lowY = peakY;
        } else if (sensors.y() < lowY) {
            lowY = sensors.y();
            pitchAtLow = sensors.pitch();
        }
    }

    private void noteDescent(Sensors sensors) {
        if (peakY > lowY) check.route().runtime().log(String.format(Locale.ROOT, "CROSSING_DESCENT depthBlocks=%.1f pitchAtLow=%.1f %s", peakY - lowY, pitchAtLow, HunterPassedWithoutCut.figures(check, sensors)));
    }

    private void measureCutFlip(Sensors sensors) {
        boolean allowed = HunterGroundBelow.cutForCrossing(check.route().world(), sensors, check.route().settings().integer("lava-anchor-margin"), check.overWater());
        long tick = check.route().outputs().nativeTick();
        if (lastCutAllowed != null && lastCutAllowed != allowed) {
            check.route().runtime().log(String.format(Locale.ROOT, "CUT_FLIP to=%s predictedFall=%.1f lavaGapBlocks=%s ticksSincePrevious=%d",
                allowed ? "ready" : "refused", HunterDropPhysics.predict(sensors).fall(), HunterGroundBelow.lavaGap(check.route().world(), sensors), tick - lastFlipTick));
            lastFlipTick = tick;
        } else if (lastCutAllowed == null) lastFlipTick = tick;
        lastCutAllowed = allowed;
    }

    private void measureCutTerms(Sensors sensors) {
        var target = check.aim().target();
        if (target == null) return;
        double distance = Math.hypot(target.getX() + 0.5 - sensors.x(), target.getZ() + 0.5 - sensors.z());
        double bound = HunterCrossingSiteRule.bound(check);
        if (distance > bound) {
            lastTerms = null;
            return;
        }
        var drop = HunterDropPhysics.catchCell(sensors);
        String terms = String.format(Locale.ROOT, "bound=%.0f gliding=%s cutForCrossing=%s nearTarget=%s dropColumnAllowed=%s noLavaBelow=%s",
            bound, sensors.gliding(), HunterGroundBelow.cutForCrossing(check.route().world(), sensors, check.route().settings().integer("lava-anchor-margin"), check.overWater()),
            HunterCrossingSiteRule.nearTarget(check, sensors.x(), sensors.z()), HunterCrossingSiteRule.onTrail(check, drop.getX(), drop.getZ()),
            HunterAirAnchorTree.noLavaBelow(check.route()));
        if (terms.equals(lastTerms)) return;
        lastTerms = terms;
        check.route().runtime().log(String.format(Locale.ROOT, "CUT_TERMS distanceToTarget=%.0f %s", distance, terms));
    }
}
