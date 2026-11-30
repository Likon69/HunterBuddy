package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterNoteGroundEntryFailure extends Action {
    private final HunterCheckContext check;
    private final Supplier<BlockPos> goal;

    public HunterNoteGroundEntryFailure(HunterCheckContext check, Supplier<BlockPos> goal) {
        super("note-ground-entry-failure");
        this.check = check;
        this.goal = goal;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        Sensors sensors = ctx.sensors();
        BlockPos target = goal.get();
        String reason = "lastPathEvent=" + sensors.lastPathEvent() + " pathing=" + sensors.baritonePathing() + " calculating=" + sensors.baritoneCalcInProgress()
            + " hasPath=" + sensors.baritoneHasPath() + " goalActive=" + sensors.baritoneGoalActive() + " inControl=" + sensors.baritoneInControl();
        check.route().runtime().log("PORTAL_GROUND_ENTRY_FAILED check=" + check.id() + " goal=" + (target == null ? "none" : target.toShortString())
            + " feet=" + check.route().world().feet().toShortString() + " " + reason);
        return fail(FailureCode.NOT_CONFIRMED, "ground entry into the portal opening failed: " + reason);
    }
}
