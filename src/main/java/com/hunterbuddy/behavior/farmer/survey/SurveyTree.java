package com.hunterbuddy.behavior.farmer.survey;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.world.MiningBounds;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.farmer.logistics.SiteAccess;
import com.hunterbuddy.behavior.nodes.flight.SteadyFlight;
import com.hunterbuddy.behavior.nodes.recovery.StopBot;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.lifecycle.TaskScope;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;

import com.hunterbuddy.behavior.trees.flight.FlyToTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;

public final class SurveyTree {
    private SurveyTree() {}

    public static Node build(SurveyContext survey) {
        Node work = new SurveyScope(survey, new Sequence("observe-survey-select-and-verify",
            preparation(survey),
            new Deferred("continuous-flight-over-measured-bands", () -> flight(survey)), outcome(survey)));
        Node attempts = new Retry(3, 0, work).on(FailureCode.UNREACHABLE, FailureCode.NO_OPTION,
            FailureCode.NO_PROGRESS, FailureCode.TIMEOUT, FailureCode.NOT_CONFIRMED);
        return new TaskScope(new MiningBounds(survey.outputs().mining(),
            point -> survey.zone() != null && survey.zone().contains(point.getX() + 0.5, point.getZ() + 0.5),
            new Selector("survey-with-return-reserve-fallback", attempts,
            new Deferred("yield-after-survey-attempts", () -> survey.policy().missionMode()
                && (survey.outcome().budgetRefused() || survey.coverage() == null || !survey.coverage().complete() || survey.temporarilyUnavailable())
                ? new InventoryMilestone("yield-incomplete-survey-to-mission", ctx -> {
                    survey.outcome().yieldToMission(survey.memory() == null ? null : survey.best(), () -> {
                        boolean missionYieldRequired = survey.outcome().budgetRefused() || survey.policy().returnRequested() || survey.temporarilyUnavailable();
                        return missionYieldRequired;
                    });
                })
                : new Sequence("return-after-survey", home(survey),
                    StopBot.withReason(ExitReason.FAILED, ctx -> survey.outcome().result()))))));
    }

    private static Node preparation(SurveyContext survey) {
        FlightPlan hold = new FlightPlan(survey.world()::feet, () -> survey.home(), false,
            survey.world(), survey.baritone(), survey.outputs());
        return new WithLease(Set.of(Resource.MOVEMENT, Resource.LOOK), LeasePolicy.WAIT,
            new SteadyFlight(hold, new Timeout(4800, new Sequence("resolve-zone-and-observe-local-chunks",
                new InitializeSurvey(survey), new ObserveSurvey(survey)))));
    }

    private static Node flight(SurveyContext survey) {
        survey.outcome().chooseSite(survey.best());
        if (survey.outcome().selected() != null && survey.world().client().player.isOnGround()
            && Math.hypot(survey.outcome().selected().x() - survey.world().feet().getX(), survey.outcome().selected().z() - survey.world().feet().getZ()) <= 32
            && survey.zone().contains(survey.world().client().player.getX(), survey.world().client().player.getZ())) return new Succeed();
        FlightPlan plan = new FlightPlan(survey.route()::initial, () -> survey.home(), false,
            survey.world(), survey.baritone(), survey.outputs());
        if (survey.outcome().selected() == null) plan.course().continueCruising();
        else plan.course().approachDestination();
        plan.pilot().observeWith(ctx -> survey.route().observe(ctx, plan));
        return new SiteAccess(() -> survey.outcome().selected(), survey.knowledge(), true, FlyToTree.build(plan));
    }

    private static Node outcome(SurveyContext survey) {
        return new Selector("site-found-or-coverage-warning",
            new Guard(new Condition("sufficient measured site found", sensors -> survey.outcome().selected() != null),
                new Sequence("reach-and-verify-site-before-mining",
                    new Deferred("access-selected-site", () -> {
                        survey.outcome().noteArrivalStand(SiteArrival.stand(survey.outcome().selected(), survey.profile(), survey.zone(), survey.world()));
                        return new SiteAccess(() -> survey.outcome().selected(), survey.knowledge(), false,
                            GroundTravel.build(survey.outcome().arrivalStand(), 0, survey.baritone(), survey.outputs()));
                    }),
                    new Deferred("verify-selected-site", () -> new Timeout(2400,
                        new VerifySite(survey.world(), survey.zone(), survey.profile(),
                            survey.knowledge(), survey.memory(), () -> survey.outcome().selected(), () -> survey.outcome().arrivalStand(), survey.verifiedSite()))),
                    new Deferred("report-verified-site", () -> survey.policy().missionMode() ? new Succeed()
                        : StopBot.withReason(ExitReason.COMPLETED, ctx -> "Site " + survey.profile().label() + " verified at "
                            + survey.outcome().selected().seed().toShortString() + ": at least " + survey.outcome().selected().quantity() + " blocks; "
                            + survey.coverageReport())))),
            new Guard(new Condition("no sufficient site selected", sensors -> survey.outcome().selected() == null),
                new Deferred("report-survey-outcome", () -> survey.policy().missionMode()
                    && (survey.outcome().interrupted() || !survey.coverage().complete()) ? new Succeed()
                    : new Sequence("return-and-report-coverage", home(survey), StopBot.withReason(ctx -> survey.outcome().result())))));
    }

    private static Node home(SurveyContext survey) {
        return new Guard(new Condition("survey home world unchanged", sensors -> survey.worldKey().equals(survey.world().storageKey())),
            FlyToTree.build(() -> survey.home(), () -> survey.home(), true, survey.world(), survey.baritone(), survey.outputs()));
    }
}
