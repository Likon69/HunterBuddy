package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMoveKind;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndCause;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndPlace;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import net.minecraft.util.math.BlockPos;

public final class HunterAdvanceUnseenTrail extends Action {
    private static final int MAX_BRANCH_SEED_WAIT_TICKS = 200;
    private static final int MAX_SURVEY_TICKS = 600;
    private final HunterRoute route;
    private int branchSeedWaitTicks;
    private int surveyTicks;
    private Long surveyCap;
    private String surveyBranch;

    public HunterAdvanceUnseenTrail(HunterRoute route) {
        super("survey-open-trail-neighborhood");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected void onActionStart(TickContext ctx) { route.movement().reset(); branchSeedWaitTicks = 0; surveyCap = null; surveyBranch = null; resetSurvey(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterModernTrail trail = route.branch().modernTrail();
            HunterMapView view = trail.view();
            if (view == null || view.branchId() == null) {
                if (++branchSeedWaitTicks >= MAX_BRANCH_SEED_WAIT_TICKS) return Success.INSTANCE;
                return new Running("waiting for the existing trail branch view");
            }
            if (!java.util.Objects.equals(surveyCap, view.cap()) || !java.util.Objects.equals(surveyBranch, view.branchId())) {
                if (surveyBranch != null) trail.resetUnseen();
                resetSurvey();
                surveyCap = view.cap();
                surveyBranch = view.branchId();
            }
            if (view.hasVisibleContinuation()) {
                resetSurvey();
                trail.resetUnseen();
                trail.noteVisibleFollow();
                return Success.INSTANCE;
            }
            if (view.state() != HunterMapView.EndState.WAIT && view.state() != HunterMapView.EndState.CLOSED) {
                resetSurvey();
                trail.resetUnseen();
                return Success.INSTANCE;
            }
            if (trail.probesConfirmed(route.pilot().course().continuing())) {
                route.branchControl().endBranch("loaded-after-neighborhood-survey", true, HunterEndPlace.LOST, ctx);
                return Success.INSTANCE;
            }
            if (view.state() == HunterMapView.EndState.WAIT) surveyTicks++;
            if (view.state() == HunterMapView.EndState.WAIT && surveyTicks >= MAX_SURVEY_TICKS) {
                resetSurvey();
                trail.refresh();
            }
            return advance(ctx, trail);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void resetSurvey() { surveyTicks = 0; }

    private NodeResult advance(TickContext ctx, HunterModernTrail trail) {
        BlockPos destination = trail.advanceUnseen(ctx.sensors(), route.branch().lastKnown());
        if (destination == null) return fail(FailureCode.UNREACHABLE, "no observation point around the trail end avoids the forbidden zones");
        if (route.movement().reached(destination, HunterMoveKind.UNSEEN)) {
            if (trail.view().state() == HunterMapView.EndState.WAIT) trail.nextUnseenProbe();
            trail.refresh();
            return new Running("checking the next direction around the open trail end");
        }
        route.flightRecovery().checkRejectedFlight(destination);
        route.branch().followHeading(trail.unseenHeading());
        route.movement().aim(destination, ctx);
        route.trailObservation().noteTrailEnd(HunterEndCause.CONTINUES);
        return new Running("loading and inspecting chunks around the open trail end");
    }
}
