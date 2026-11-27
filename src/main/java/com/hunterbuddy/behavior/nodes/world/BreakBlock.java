package com.hunterbuddy.behavior.nodes.world;

import meteordevelopment.meteorclient.utils.player.Rotations;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.progress.ProgressEvidence;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import com.hunterbuddy.behavior.mc.world.MiningBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.modules.mine.EnemyBlocks;
import java.util.Objects;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;

public final class BreakBlock extends Action {
    public enum Look { VISIBLE, SILENT, SILENT_EXCEPT_VANILLA, UP }

    private static final float STRAIGHT_UP_DEGREES = -90f;
    private final Key<BlockPos> posKey;
    private final boolean feetBelow;
    private final boolean silent;
    private final boolean vanillaVisible;
    private final boolean straightUp;
    private final WorldReader world;
    private final Outputs outputs;
    private BlockPos pos;
    private Stage stage;
    private int emptyTicks;
    private long queuedAt;
    private ExitReason lastExit;

    public BreakBlock(Key<BlockPos> posKey, boolean feetBelow, WorldReader world, Outputs outputs) {
        this(posKey, feetBelow, Look.VISIBLE, world, outputs);
    }

    public BreakBlock(Key<BlockPos> posKey, boolean feetBelow, Look look, WorldReader world, Outputs outputs) {
        super("break-block");
        this.posKey = Objects.requireNonNull(posKey);
        this.feetBelow = feetBelow;
        this.silent = look == Look.SILENT || look == Look.SILENT_EXCEPT_VANILLA;
        this.straightUp = look == Look.UP;
        this.vanillaVisible = look == Look.SILENT_EXCEPT_VANILLA;
        this.world = Objects.requireNonNull(world);
        this.outputs = Objects.requireNonNull(outputs);
        limit(300);
    }

    @Override
    protected String target(TickContext ctx) {
        return ctx.bb().get(ctx.owner(), posKey).map(Object::toString).orElse("missing-block");
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        BlockPos next = ctx.bb().get(ctx.owner(), posKey).orElse(null);
        boolean resume = Objects.equals(pos, next) && (lastExit == ExitReason.PREEMPTED || lastExit == ExitReason.PAUSED
            || lastExit == ExitReason.GUARD_LOST);
        pos = next;
        if (!resume) {
            stage = Stage.READY;
            queuedAt = -40;
        }
        emptyTicks = 0;
        lastExit = null;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        BlockPos wanted = ctx.bb().get(ctx.owner(), posKey).orElse(pos);
        if (wanted != null && !wanted.equals(pos)) {
            outputs.mining().releaseClick();
            pos = wanted;
            stage = Stage.READY;
            queuedAt = -40;
            emptyTicks = 0;
        }
        if (pos == null) return fail(FailureCode.NO_OPTION, "mining position is missing");
        if (!world.inBounds(pos) || !world.loaded(pos)) return fail(FailureCode.UNREACHABLE, "mining position outside loaded world");
        MiningBridge mining = outputs.mining();
        if (world.cleared(pos)) {
            mining.releaseClick();
            emptyTicks++;
            if (stage == Stage.VANILLA && emptyTicks < 2) return new Running("confirming vanilla air for 2 Pre ticks");
            if (stage != Stage.READY && !mining.confirmed(pos)) return new Running("waiting for server block confirmation");
            if (stage != Stage.READY && !ctx.progress(new ProgressEvidence(EvidenceKind.BLOCK_CONFIRMED, 1, "block=" + pos))) {
                return new Running("block confirmation rejected=setback");
            }
            return Success.INSTANCE;
        }
        emptyTicks = 0;
        String refusal = mining.refusal();
        if (refusal != null) return fail(FailureCode.REFUSED, refusal);
        if (world.hardness(pos) < 0 || mining.protectedBlock(pos)) return fail(FailureCode.REFUSED, "unbreakable or protected block=" + pos + " type=" + Registries.BLOCK.getId(world.state(pos).getBlock()));
        if (feetBelow && ctx.sensors().y() >= pos.getY()) return fail(FailureCode.REFUSED, "feet must remain below the mined block");
        TargetPoint center = new TargetPoint(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        TargetPoint eyes = world.eyes();
        var player = world.client().player;
        if (!BlockReach.within(player.getEyePos(), pos, player.getBlockInteractionRange())) return fail(FailureCode.UNREACHABLE, "mining position is out of reach");
        if (!mining.canQueue(pos)) return new Running("HMine is finishing its engaged block");
        boolean overTheEyes = pos.getX() == (int) Math.floor(eyes.x()) && pos.getZ() == (int) Math.floor(eyes.z());
        LookChoice choice = chooseLook(straightUp, overTheEyes, this.silent, vanillaVisible, mining.vanilla(pos));
        boolean silent = choice == LookChoice.TOWARDS_SILENT;
        LookIntent desired = Conditions.towards(eyes, center);
        LookIntent look = choice == LookChoice.STRAIGHT_UP_VISIBLE ? new LookIntent(ctx.sensors().yaw(), STRAIGHT_UP_DEGREES, false)
            : new LookIntent(ctx.sensors().yaw() + Conditions.wrap(desired.yaw() - ctx.sensors().yaw()), desired.pitch(), silent);
        outputs.look(ctx.owner(), look);
        int tool = mining.bestTool(pos);
        if (tool >= 0) {
            outputs.slot(ctx.owner(), new SlotIntent(tool, true));
            boolean borrowed = outputs.slotBorrowedRecently(outputs.nativeTick());
            if (ctx.sensors().selectedSlot() != tool || !borrowed && (ctx.sensors().serverSlot() != tool || !outputs.slotSettled(tool))) {
                mining.releaseClick();
                return new Running("selecting mining tool");
            }
        }
        if (!(silent ? facingServer(look) : Conditions.facing(ctx.sensors(), look))) {
            mining.releaseClick();
            return new Running("aligning visible mining look");
        }
        if (stage == Stage.READY) mining.prepare(ctx, pos);
        if (!silent && stage != Stage.PACKET && mining.vanilla(pos) && mining.holdVanilla(ctx, pos)) stage = Stage.VANILLA;
        else {
            mining.releaseClick();
            if (stage != Stage.PACKET || outputs.nativeTick() - queuedAt >= 40) {
                mining.queue(ctx, pos, EnemyBlocks.facing(pos));
                stage = Stage.PACKET;
                queuedAt = outputs.nativeTick();
            }
        }
        return new Running("mining block=" + pos + " via=" + stage);
    }

    enum LookChoice { STRAIGHT_UP_VISIBLE, TOWARDS_SILENT, TOWARDS_VISIBLE }

    static LookChoice chooseLook(boolean straightUp, boolean overTheEyes, boolean baseSilent, boolean vanillaVisible, boolean vanilla) {
        if (straightUp) {
            if (overTheEyes) return LookChoice.STRAIGHT_UP_VISIBLE;
            return vanilla ? LookChoice.TOWARDS_VISIBLE : LookChoice.TOWARDS_SILENT;
        }
        return baseSilent && !(vanillaVisible && vanilla) ? LookChoice.TOWARDS_SILENT : LookChoice.TOWARDS_VISIBLE;
    }

    private static boolean facingServer(LookIntent look) {
        return Math.abs(Conditions.wrap(Conditions.wrap(look.yaw()) - Conditions.wrap(Rotations.serverYaw))) <= Conditions.LOOK_TOLERANCE
            && Math.abs(look.pitch() - Rotations.serverPitch) <= Conditions.LOOK_TOLERANCE;
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) {
        outputs.mining().releaseClick();
        lastExit = reason;
    }

    @Override
    protected void onReset() {
        pos = null;
        stage = Stage.READY;
        lastExit = null;
        queuedAt = -40;
        emptyTicks = 0;
    }

    private enum Stage {
        READY, PACKET, VANILLA
    }
}
