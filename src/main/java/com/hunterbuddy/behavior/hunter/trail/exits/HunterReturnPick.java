package com.hunterbuddy.behavior.hunter.trail.exits;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class HunterReturnPick {
    public record Pick(HunterExit exit, List<Long> path) {}

    private final HunterExitReturn planner = new HunterExitReturn();
    private final Consumer<String> log;
    private final Predicate<HunterExit> inArea;
    private final Set<String> refused = new HashSet<>();
    private final Set<String> known = new HashSet<>();
    private String asked;
    private boolean pending;

    public HunterReturnPick(Consumer<String> log, Predicate<HunterExit> inArea) {
        this.log = log;
        this.inArea = inArea;
    }

    public boolean pending() { return pending; }

    private void clearRefusals() {
        refused.clear();
    }

    public void forget() {
        clearRefusals();
        known.clear();
        pending = false;
    }

    public Optional<Pick> pick(List<HunterExit> open, String returning, long here, HunterExitReturn.Terrain terrain) {
        List<HunterExit> targets = open.stream().filter(inArea)
            .filter(exit -> exit.status() == HunterExit.Status.EXPLORE && (returning == null || exit.id().equals(returning))).toList().reversed();
        if (!Objects.equals(asked, returning)) forget();
        asked = returning;
        if (targets.stream().anyMatch(exit -> !known.contains(exit.id()))) clearRefusals();
        targets.forEach(exit -> known.add(exit.id()));
        pending = false;
        HunterExit next = targets.stream().filter(exit -> !refused.contains(exit.id())).findFirst().orElse(null);
        if (next == null) return Optional.empty();
        Optional<HunterExitReturn.Hit> hit = planner.search(here, List.of(next), terrain);
        if (hit.isPresent()) {
            clearRefusals();
            return hit.map(found -> new Pick(found.exit(), found.path()));
        }
        log.accept("RETURN_REFUSED exit=" + next.id() + " reason=" + HunterExitReturn.NO_PATH + " budget=" + (planner.budgetExhausted() ? "exhausted" : "none")
            + planner.diagnosis(next, here, terrain));
        refused.add(next.id());
        pending = targets.stream().anyMatch(exit -> !refused.contains(exit.id()));
        return Optional.empty();
    }
}
