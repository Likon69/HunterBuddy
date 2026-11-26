package com.hunterbuddy.behavior.nodes.flight;

import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.PostTickable;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.runtime.RocketAction;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.MovementIntent;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.util.Rockets;

public final class TakeoffElytra extends RocketAction implements PostTickable {
    public record Pitch(Float fixed) {
        public static final Pitch AUTO = new Pitch(null);

        public static Pitch fixed(float degrees) { return new Pitch(degrees); }

        float resolve(boolean gliding) { return fixed != null ? fixed : gliding ? -20 : -60; }
    }

    private final Key<Integer> slotKey;
    private final Key<Float> yawKey;
    private final Pitch pitch;
    private final WorldReader world;
    private final Outputs outputs;
    private Stage stage;

    public TakeoffElytra(Key<Integer> slotKey, WorldReader world, Outputs outputs) {
        this(slotKey, null, world, outputs);
    }

    public TakeoffElytra(Key<Integer> slotKey, Key<Float> yawKey, WorldReader world, Outputs outputs) {
        this(slotKey, yawKey, Pitch.AUTO, world, outputs);
    }

    public TakeoffElytra(Key<Integer> slotKey, Key<Float> yawKey, Pitch pitch, WorldReader world, Outputs outputs) {
        super("takeoff-elytra"); this.slotKey = slotKey; this.world = world; this.outputs = outputs;
        this.yawKey = yawKey;
        this.pitch = pitch;
    }

    @Override
    protected void onActionStart(TickContext ctx) { stage = Stage.READY; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (stage == Stage.ACTIVE && !outputs.flight().running() && !outputs.flight().succeeded() && outputs.flight().failure() == null) stage = Stage.READY;
        int slot = ctx.bb().get(ctx.owner(), slotKey).orElse(-1);
        if (stage == Stage.READY && !outputs.flight().canTakeoff(slot)) return fail(FailureCode.MISSING_ITEM, "usable elytra and plain hotbar rockets above the reserve required");
        outputs.slot(ctx.owner(), new SlotIntent(slot, true));
        if (ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot || !outputs.slotSettled(slot)) return new Running("settling takeoff rocket slot");
        if (stage == Stage.READY) {
            outputs.flight().start(ctx, slot);
            stage = Stage.ACTIVE;
        }
        if (outputs.flight().succeeded()) {
            return ctx.progress(new ProgressEvidence(EvidenceKind.MILESTONE, 1,
                "native takeoff confirmed")) ? Success.INSTANCE : new Running("takeoff confirmation rejected=setback");
        }
        if (outputs.flight().failure() != null) return fail(FailureCode.NOT_CONFIRMED, outputs.flight().failure());
        float yaw = yawKey == null ? ctx.sensors().yaw() : ctx.bb().get(ctx.owner(), yawKey).orElse(ctx.sensors().yaw());
        outputs.look(ctx.owner(), new LookIntent(yaw, pitch.resolve(ctx.sensors().gliding())));
        outputs.flight().pre(ctx);
        outputs.movement(ctx.owner(), new MovementIntent(false, false, false, false, outputs.flight().jumpPressed(), false, false));
        return new Running("native ElytraTakeoff Pre/Post");
    }

    @Override
    public void tickPost(TickContext ctx) { if (stage == Stage.ACTIVE) outputs.flight().post(ctx); }
    @Override
    protected void onResume(TickContext ctx, long ticks, long ms) { ctx.bb().set(ctx.owner(), slotKey, world.findSlot(Rockets::isPlain)); }
    @Override
    protected void onSuspend(TickContext ctx) { outputs.flight().cancel(); stage = Stage.READY; }
    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { outputs.flight().cancel(); }
    private enum Stage { READY, ACTIVE }
}
