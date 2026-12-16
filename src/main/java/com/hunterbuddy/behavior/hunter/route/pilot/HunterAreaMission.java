package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterEndWhenNothingToAcquire;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class HunterAreaMission {
    private final HunterAcquisition acquisition;
    private Set<String> lastRemaining = Set.of();
    private Set<String> lastUnreachable = Set.of();

    HunterAreaMission(HunterAcquisition acquisition) { this.acquisition = acquisition; }

    NodeResult confirm(HunterRoute route, List<HunterExit> exits, boolean dataReady) {
        if (!dataReady && !route.choice().areaSelectionExpired()) return waiting("waiting for area frontier data");
        Set<String> unreachable = route.choice().unreachableInArea();
        Set<String> remaining = new HashSet<>(route.choice().deferredInArea());
        remaining.addAll(unreachable);
        for (HunterExit exit : exits) {
            String id = HunterReturnDecision.transitId(exit);
            remaining.add(id);
            unreachable.add(id);
        }
        boolean confirmed = dataReady && confirmed(remaining, unreachable);
        if (!confirmed && !route.choice().areaSelectionExpired()) {
            route.choice().recheckAreaBranches();
            return new Running("confirming area exhaustion");
        }
        var kind = result(confirmed && route.session().area().contains(route.player().feet()), remaining);
        route.runState().finishArea(kind, remaining.size(), unreachable.size());
        return Success.INSTANCE;
    }

    static HunterRouteEnd.Kind result(boolean confirmed, Set<String> remaining) {
        return confirmed && remaining.isEmpty() ? HunterRouteEnd.Kind.AREA_COMPLETE : HunterRouteEnd.Kind.AREA_PARTIAL;
    }

    boolean confirmed(Set<String> remaining, Set<String> unreachable) {
        if (!lastRemaining.equals(remaining) || !lastUnreachable.equals(unreachable)) {
            acquisition.clearEmptyVerdicts();
            lastRemaining = Set.copyOf(remaining);
            lastUnreachable = Set.copyOf(unreachable);
        }
        return acquisition.noteNothingToAcquire() >= HunterEndWhenNothingToAcquire.VERDICTS;
    }

    void following() { acquisition.clearEmptyVerdicts(); }

    NodeResult waiting(String reason) {
        acquisition.clearEmptyVerdicts();
        return new Running(reason);
    }
}
