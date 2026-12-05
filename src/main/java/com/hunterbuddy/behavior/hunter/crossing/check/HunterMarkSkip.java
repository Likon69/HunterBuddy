package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.concurrent.CompletableFuture;

public final class HunterMarkSkip extends Action {
    private static final int SLOW_SAVE_TICKS = 40;
    private final HunterCheckContext check;
    private final HunterNode.Skip status;
    private CompletableFuture<Void> saving;
    private long startedTick;

    public HunterMarkSkip(HunterCheckContext check, HunterNode.Skip status) {
        super(status == HunterNode.Skip.EXPLORED ? "mark-skip-explored" : "abandon-skip");
        this.check = check;
        this.status = status;
        limit(check.route().settings().integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { saving = null; startedTick = ctx.tick(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.inPlace()) return Success.INSTANCE;
            if (saving == null) saving = check.route().sessionKeeper().markSkip(check.skipNode(), status);
            if (saving == null || !saving.isDone()) return new Running("persisting portal skip status=" + status);
            saving.join();
            if (ctx.tick() - startedTick > SLOW_SAVE_TICKS) check.route().runtime().log("SKIP_SAVE_SLOW status=" + status + " ticks=" + (ctx.tick() - startedTick));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
