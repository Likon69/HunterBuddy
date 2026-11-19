package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

final class HunterReturnPick {
    record Pick(HunterExit exit, List<Long> path) {}

    private final HunterExitReturn planner = new HunterExitReturn();
    private final Consumer<String> log;

    HunterReturnPick(Consumer<String> log) { this.log = log; }

    Optional<Pick> pick(List<HunterExit> open, String returning, long here, HunterExitReturn.Terrain terrain) {
        List<HunterExit> targets = open.stream()
            .filter(exit -> exit.status() == HunterExit.Status.EXPLORE && (returning == null || exit.id().equals(returning))).toList();
        for (HunterExit exit : targets.reversed()) {
            Optional<HunterExitReturn.Hit> hit = planner.search(here, List.of(exit), terrain);
            if (hit.isPresent()) return hit.map(found -> new Pick(found.exit(), found.path()));
            log.accept("RETURN_REFUSED exit=" + exit.id() + " reason=" + HunterExitReturn.NO_PATH + " budget=" + (planner.budgetExhausted() ? "exhausted" : "none"));
        }
        return Optional.empty();
    }
}
