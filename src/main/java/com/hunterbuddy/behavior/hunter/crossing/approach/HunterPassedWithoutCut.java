package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCrossingDiag;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirApproach;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirLeg;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropPhysics;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterCellText;
import java.util.Locale;
import net.minecraft.util.math.BlockPos;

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
            int retry = leg.approach().climbs() && lavaFloorPass(ctx.sensors()) && !leg.approach().climbBlocked() && leg.approach().climbRoom(ctx.sensors())
                ? check.aim().takeClimbRetry() : 0;
            if (retry > 0) {
                check.route().runtime().log("CLIMB_RETRY check=" + check.id() + " retry=" + retry + " feetY=" + ctx.sensors().feetY() + " " + figures(check, ctx.sensors()));
                leg.approach().restartAim(ctx.sensors());
                leg.watch().handOff();
                return new Running("climbing, then approaching the same target again after a pass over lava");
            }
            check.aim().noteAirPassFailed();
            if (failedTakeoff(leg.approach().passed(ctx.sensors()), leg.approach().distance(ctx.sensors()), HunterCrossingSiteRule.bound(check))) check.aim().noteTakeoffFailed();
            check.route().runtime().log(report(ctx));
            String figures = cutFigures(ctx.sensors());
            check.route().runtime().log("PASSED_WITHOUT_CUT_FIGURES check=" + check.id() + " " + figures);
            String reason = "air crossing passed its target or stopped before cutting";
            check.aim().noteDiagnostic(HunterCrossingDiag.cut(reason, leg.approach().point(), check.route().player().feet(), figures, HunterCrossingDiag.bot(ctx.sensors())));
            return fail(FailureCode.UNREACHABLE, reason);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean lavaFloorPass(Sensors sensors) {
        HunterGroundBelow.Floor under = HunterGroundBelow.scan(check.route().world(), HunterDropPhysics.Motion.of(sensors).feet());
        return under != null && under.lava() && !HunterGroundBelow.cutForCrossing(check.route().world(), sensors, check.route().settings().integer("lava-anchor-margin"), check.overWater());
    }

    static boolean failedTakeoff(boolean passed, double distance, double bound) { return !passed && distance > bound; }

    private String cutFigures(Sensors sensors) { return figures(check, sensors); }

    static String figures(HunterCheckContext check, Sensors sensors) {
        HunterGroundBelow.Floor under = HunterGroundBelow.scan(check.route().world(), HunterDropPhysics.Motion.of(sensors).feet());
        return "anchorY=" + HunterDropPhysics.predict(sensors).cell().getY() + " lavaY=" + (under != null && under.lava() ? String.valueOf(under.cell().getY()) : "none")
            + " margin=" + check.route().settings().integer("lava-anchor-margin") + " flightY=" + check.aim().flightY();
    }

    private String report(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        HunterAirApproach approach = leg.approach();
        boolean safeToCut = HunterGroundBelow.cutForCrossing(check.route().world(), sensors, check.route().settings().integer("lava-anchor-margin"), check.overWater());
        BlockPos predicted = HunterDropPhysics.predict(sensors).cell();
        HunterGroundBelow.Floor under = HunterGroundBelow.scan(check.route().world(), HunterDropPhysics.Motion.of(sensors).feet());
        HunterGroundBelow.Floor ahead = HunterGroundBelow.scan(check.route().world(), new BlockPos(predicted.getX(), sensors.feetY(), predicted.getZ()));
        BlockPos nativeGoal = ctx.bb().get(ctx.owner(), HunterNativeCourse.destinationKey()).orElse(null);
        return String.format(Locale.ROOT,
            "PASSED_WITHOUT_CUT check=%s player=%.1f,%.1f,%.1f target=%s distance=%.1f lateral=%.1f gliding=%b safeToCut=%b stopped=%b passed=%b own=%b inLava=%b velocity=%.3f,%.3f,%.3f floor=%s predictedFloor=%s predictedDelta=%.1f,%.1f desiredDelta=%s nativeDelta=%s",
            check.id(), sensors.x(), sensors.y(), sensors.z(), HunterCellText.of(approach.point()), approach.distance(sensors),
            approach.lateral(sensors), sensors.gliding(), safeToCut, leg.watch().stopped(), approach.passed(sensors), check.route().outputs().ownElytra(),
            sensors.inLava(), sensors.velocityX(), sensors.velocityY(), sensors.velocityZ(), floorText(under, sensors), floorText(ahead, sensors),
            predicted.getX() + 0.5 - sensors.x(), predicted.getZ() + 0.5 - sensors.z(), delta(approach.commanded(), sensors), delta(nativeGoal, sensors));
    }

    private static String floorText(HunterGroundBelow.Floor floor, Sensors sensors) {
        if (floor == null) return "unknown";
        String kind = floor.lava() ? "lava" : floor.solid() ? "solid" : "fluid";
        return String.format(Locale.ROOT, "%s:%.1f", kind, sensors.y() - floor.cell().getY() - 1);
    }

    private static String delta(BlockPos point, Sensors sensors) {
        return point == null ? "unknown" : String.format(Locale.ROOT, "%.1f,%.1f,%.1f",
            point.getX() + 0.5 - sensors.x(), point.getY() - sensors.y(), point.getZ() + 0.5 - sensors.z());
    }
}
