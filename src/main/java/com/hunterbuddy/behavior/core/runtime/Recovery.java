package com.hunterbuddy.behavior.core.runtime;

import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.nodes.lifecycle.ClearScope;
import com.hunterbuddy.behavior.nodes.lifecycle.MarkFailed;
import com.hunterbuddy.behavior.nodes.lifecycle.ResetBudget;
import com.hunterbuddy.behavior.nodes.recovery.SafeRestart;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.trace.Kind;
import com.hunterbuddy.behavior.trace.TraceReasons;
import java.util.function.Consumer;
import java.util.function.Supplier;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;

public final class Recovery extends Composite {
    private int level;
    private final RecoveryContext target;
    private final SafeRestart idle;
    private boolean restartReady;
    private int activeLevel;
    private final Node levelTwo;
    private final Node levelThree;

    public Recovery(Node levelTwo, Node levelThree, Consumer<String> alert, RestartBudget restarts,
                    Supplier<RestartLimit> limit) {
        this(new RecoveryContext(), levelTwo, levelThree, new SafeRestart(alert, restarts, limit));
    }

    private Recovery(RecoveryContext target, Node levelTwo, Node levelThree, SafeRestart idle) {
        super("recovery",
            new Sequence("reset-task", new ClearScope(Scope.TASK, ctx -> target.taskOwner()), new Succeed()),
            new Timeout(12_000, levelTwo),
            new Timeout(12_000, new Sequence("alternative", new MarkFailed(TickContext.CURRENT_TARGET, ctx -> target.taskOwner()),
                new ResetBudget("all", ctx -> target.taskOwner()), levelThree, new Succeed())),
            idle);
        this.target = target;
        this.idle = idle;
        this.levelTwo = levelTwo;
        this.levelThree = levelThree;
    }

    public void next(TickContext ctx) {
        halt(ctx, ExitReason.ABORTED);
        level = Math.min(4, level + 1);
        ctx.event(this, Kind.RECOVERY, null, TraceReasons.ENTER, "level=" + level);
    }

    public void reset() {
        if (active()) throw new IllegalStateException("cannot reset active recovery");
        level = 0;
        restartReady = false;
    }

    public int level() {
        return level;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (activeLevel < 1) return fail(FailureCode.FAULT, "recovery level is not set");
        NodeResult result = children().get(activeLevel - 1).execute(ctx);
        if (activeLevel != 4 || !(result instanceof Success)) return result;
        restartReady = idle.restartReady();
        return result;
    }

    @Override
    protected void onStart(TickContext ctx) {
        restartReady = false;
        activeLevel = level;
    }

    public void taskOwner(String owner) {
        if (active() && !target.taskOwner().equals(owner)) throw new IllegalStateException("cannot change active recovery owner");
        target.taskOwner(owner);
        if (!active()) {
            TreeValidator.bind(levelTwo, levelTwo.path(), owner, Hook.RECOVERY);
            TreeValidator.bind(levelThree, levelThree.path(), owner, Hook.RECOVERY);
        }
    }

    public String taskOwner() {
        return target.taskOwner();
    }

    public boolean restartReady() {
        return restartReady;
    }

    public void provenProgress() {
        level = 0;
    }
}
