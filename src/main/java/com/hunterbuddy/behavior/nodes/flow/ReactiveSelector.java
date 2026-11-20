package com.hunterbuddy.behavior.nodes.flow;

import com.hunterbuddy.behavior.core.runtime.Composite;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hooks.Hook;
import java.util.Set;

public final class ReactiveSelector extends Composite {
    private int selected = -1;
    private Hook successfulHook;
    private final boolean hookRoot;

    public ReactiveSelector(String name, Node... children) {
        this(name, false, children);
    }

    private ReactiveSelector(String name, boolean hookRoot, Node... children) {
        super(name, children);
        this.hookRoot = hookRoot;
        for (int i = 0; i < children.length; i++) {
            if (children[i].active()) {
                if (selected >= 0) throw new IllegalArgumentException("multiple active ReactiveSelector branches");
                selected = i;
            }
        }
    }

    public static ReactiveSelector hooks(Node... entries) {
        return new ReactiveSelector("root", true, entries);
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        successfulHook = null;
        String lastFailure = null;
        int candidate = firstEligible(ctx, 0, selected < 0 ? children().size() : selected + 1);
        if (selected < 0) {
            for (int i = 0; i < children().size(); i++) {
                if (i != candidate && children().get(i).suspended()) children().get(i).halt(ctx, ExitReason.PREEMPTED);
            }
        }
        if (selected >= 0 && candidate != selected) {
            children().get(selected).halt(ctx, candidate >= 0 ? ExitReason.PREEMPTED : ExitReason.GUARD_LOST);
            int after = selected + 1;
            selected = -1;
            if (candidate < 0) candidate = firstEligible(ctx, after, children().size());
        }
        while (candidate >= 0) {
            Guard guard = (Guard) children().get(candidate);
            selected = candidate;
            NodeResult result = guard.execute(ctx);
            if (hookRoot && guard.hook() == Hook.BOT && !(result instanceof Failure)) endIdleWait(ctx);
            if (result instanceof Running) return result;
            if (hookRoot && guard.hook() == Hook.BOT) ctx.targetCompleted(!(result instanceof Failure));
            selected = -1;
            if (!(result instanceof Failure)) {
                successfulHook = guard.hook();
                return result;
            }
            lastFailure = ((Failure) result).reason();
            guard.failedAt(ctx.tick());
            if (hookRoot && guard.hook() == Hook.BOT && result instanceof Failure failure && failure.code() == FailureCode.UNREACHABLE) {
                return failure;
            }
            if (hookRoot && guard.hook() == Hook.BOT && children().stream().anyMatch(child -> child.hook() == Hook.IDLE)) {
                guard.deferRetry(ctx.tick() + 20);
            }
            candidate = firstEligible(ctx, candidate + 1, children().size());
        }
        return fail(FailureCode.NO_OPTION, lastFailure == null ? name() : name() + ": " + lastFailure);
    }

    private int firstEligible(TickContext ctx, int from, int to) {
        for (int i = from; i < to; i++) {
            if (!(children().get(i) instanceof Guard guard)) throw new IllegalStateException("ReactiveSelector child must be Guard");
            if (guard.cooledDown(ctx.tick()) && guard.eligible(ctx)) return i;
        }
        return -1;
    }

    public void detachForRebuild(Set<Node> retained) {
        detach(retained);
        selected = -1;
    }

    public Hook successfulHook() {
        return successfulHook;
    }

    public void resumeBotRetries() {
        for (Node child : children()) {
            if (child instanceof Guard guard && child.hook() == Hook.BOT) guard.resumeRetries();
        }
    }

    private void endIdleWait(TickContext ctx) {
        ctx.endIdlePeriod();
        for (Node child : children()) {
            if (child.hook() == Hook.IDLE && !child.active()) child.resetMemory();
        }
    }

    @Override
    protected void onSuspend(TickContext ctx) {
        selected = -1;
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        selected = -1;
        if (reason == ExitReason.STOPPED) resumeBotRetries();
    }
}
