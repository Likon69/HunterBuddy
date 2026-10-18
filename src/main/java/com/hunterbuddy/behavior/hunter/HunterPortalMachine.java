package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.Sequence;
import com.hunterbuddy.behavior.nodes.Timeout;

public final class HunterPortalMachine extends Composite {
    private final HunterCheckContext check;
    private Stage stage = Stage.NAVIGATE;

    public HunterPortalMachine(HunterCheckContext check) {
        super("hunter-portal-check-state-machine", bounded(check, new HunterCheckNavigate(check)), bounded(check, new HunterCheckSite(check)),
            bounded(check, new HunterCheckBuild(check)), bounded(check, new HunterCheckIgnite(check)), bounded(check, new HunterCheckEnter(check)),
            bounded(check, new HunterCheckLoad(check)),
            bounded(check, new Sequence("hunter-observe-classify-and-survey-arrival", new HunterCheckObserve(check), new HunterCheckSurvey(check))),
            bounded(check, new HunterCheckReturn(check)),
            new Timeout(check.route.settings.integer("portal-cleanup-seconds") * 20, new HunterCheckCleanup(check)),
            bounded(check, new HunterCheckPersist(check)), bounded(check, new HunterCheckAbort(check)));
        this.check = check;
    }

    private static Node bounded(HunterCheckContext check, Node node) { return new Timeout(check.route.settings.integer("portal-stage-seconds") * 20, node); }

    @Override
    protected void onStart(TickContext ctx) { stage = Stage.NAVIGATE; check.begin(stage.name()); }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        try {
            NodeResult result = children().get(stage.ordinal()).execute(ctx);
            if (result instanceof Failure failure) return failed(failure.code() + ": " + failure.reason());
            if (!(result instanceof Success)) return result;
            if (stage == Stage.PERSIST) return Success.INSTANCE;
            Stage next = stage == Stage.ABORT ? Stage.PERSIST : Stage.values()[stage.ordinal() + 1];
            if (stage == Stage.SITE_CHECK && check.sourcePortal != null) next = Stage.ENTER;
            stage = next; check.begin(stage.name());
            return new Running("portal check advancing to " + stage);
        } catch (RuntimeException ex) { return failed(ex.getClass().getSimpleName() + ": " + ex.getMessage()); }
    }

    private NodeResult failed(String reason) {
        if (stage == Stage.PERSIST || stage == Stage.ABORT) {
            check.fatal = true;
            check.route.result = "portal check could not persist: " + reason;
            check.detail = check.route.result;
            check.flags.add("PERSIST_FAILED");
            check.route.runtime.log("PORTAL_PERSIST_FAILED reason=" + check.route.result);
            return new Failure(FailureCode.FAULT, check.route.result);
        }
        HunterCheckRecord.Result result = stage == Stage.RETURN ? HunterCheckRecord.Result.FAILED_RETURN
            : stage == Stage.BUILD || stage == Stage.IGNITE ? HunterCheckRecord.Result.FAILED_PLACEMENT : HunterCheckRecord.Result.ABORTED;
        check.abort(stage + ": " + reason, result);
        if (stage == Stage.NAVIGATE) check.route.returnHome("portal navigation failed: " + reason);
        stage = Stage.ABORT; check.begin(stage.name());
        return new Running("portal check aborting: " + reason);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        check.route.passage.clear();
        check.placed.forEach(check.route.outputs.mining()::forgetTemporaryBlock);
        if (reason == ExitReason.COMPLETED || check.persisted) return;
        if (!check.placed.isEmpty() && !check.flags.contains("FRAME_RECOVERED")) check.flags.add("SOURCE_FRAME_REMAINS");
        if (!check.flags.contains("PERSIST_FAILED")) check.abort("check interrupted: " + reason,
            stage == Stage.RETURN && reason == ExitReason.WORLD_CHANGED ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
        check.finishStage();
        check.route.runtime.persistCheck(check, true).exceptionally(ex -> {
            check.route.runtime.log("PORTAL_INTERRUPTED_SAVE_FAILED reason=" + ex.getMessage()); return null;
        });
    }

    private enum Stage { NAVIGATE, SITE_CHECK, BUILD, IGNITE, ENTER, DESTINATION_LOAD, OBSERVE_CLASSIFY, RETURN, CLEANUP, PERSIST, ABORT }
}
