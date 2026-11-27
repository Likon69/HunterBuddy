package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.function.Consumer;

final class HunterOpenGlide extends Action {
    private final Outputs outputs;
    private final Consumer<String> log;
    private boolean lastPressed;
    private boolean centredNoted;

    HunterOpenGlide(Outputs outputs, Consumer<String> log) {
        super("open-glide-by-jump");
        this.outputs = outputs;
        this.log = log;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        lastPressed = false;
        centredNoted = false;
    }

    static String stage(boolean onGround, HunterCentring.Offset offset) { return !onGround ? "airborne" : offset.off() ? "uncentred" : "centred"; }

    static boolean jumpWanted(boolean onGround, double velocityY) { return onGround || velocityY < 0; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        if (sensors.gliding()) return Success.INSTANCE;
        if (sensors.inWater() || sensors.submerged()) return fail(FailureCode.REFUSED, "the glide cannot open in the water");
        HunterCentring.Offset offset = HunterCentring.offset(sensors.x(), sensors.z());
        if (sensors.onGround() && offset.off()) {
            outputs.movement(ctx.owner(), HunterCentring.toward(offset, sensors.yaw(), false));
            lastPressed = false;
            return new Running("centring on the cell before the jump");
        }
        if (!centredNoted) {
            centredNoted = true;
            log.accept(String.format(java.util.Locale.ROOT, "ROCKET_ASCENT stage=%s dx=%.2f dz=%.2f off=%b", stage(sensors.onGround(), offset), offset.dx(), offset.dz(), offset.off()));
        }
        boolean press = jumpWanted(sensors.onGround(), sensors.velocityY()) && !lastPressed;
        lastPressed = press;
        outputs.movement(ctx.owner(), new MovementIntent(false, false, false, false, press, false, false));
        return new Running("opening the glide: a jump, then a new press while falling");
    }
}
