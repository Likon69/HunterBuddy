package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;

final class HunterExitArrival {
    private final HunterExitRegistry exits;
    private final HunterRouteSession session;
    private final HunterPilotPosition position;
    private final HunterRouteRuntime runtime;
    private final HunterRunState runState;
    private final HunterCurrentReturn currentReturn;
    private final HunterExitPeeks peeks;
    private final HunterNewExits newExits;
    private final HunterFrontDeparture frontDeparture;

    void reachExit(long here) {
        if (!currentReturn.active()) return;
        exits.byId(currentReturn.id()).filter(HunterExit::open).filter(exit -> within(exit, here)).ifPresent(this::arrive);
    }

    boolean within(HunterExit exit, long here) {
        return exit.cells().stream().anyMatch(cell -> HunterFrontPath.cellsApart(cell, here) <= marginCells());
    }

    void arrive(HunterExit exit) {
        if (peeks.current() != null) {
            if (!peeks.current().back()) return;
            runtime.log("PEEK_END id=" + peeks.current().exit() + " result=" + peeks.current().result() + " ticks="
                + (runState.clockTick() - peeks.current().started())
                + " received=" + peeks.current().received() + " newExits=" + peeks.current().newExits());
            peeks.clear();
            frontDeparture.ended();
        }
        peeks.forgetBranch(exit.id());
        newExits.clear();
        exits.engage(exit.id());
        currentReturn.end("reached");
    }

    int marginCells() { return (int) Math.ceil(position.landingMargin() / HunterPilotCourse.CELL_BLOCKS); }

    void closeReached(long here) {
        exits.open(session.dimension()).stream().filter(exit -> !peeks.reserves(exit)
            && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().contains(here)).map(HunterExit::id).forEach(exits::close);
    }

    void closeReceived() {
        exits.open(session.dimension()).stream().filter(exit -> !peeks.reserves(exit)
            && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().stream().noneMatch(position::touchesUnreceived))
            .map(HunterExit::id).forEach(id -> exits.close(id, "received"));
    }

    HunterExitArrival(HunterExitRegistry exits, HunterRouteSession session, HunterPilotPosition position, HunterRouteRuntime runtime, HunterRunState runState, HunterCurrentReturn currentReturn, HunterExitPeeks peeks, HunterNewExits newExits, HunterFrontDeparture frontDeparture) {
        this.exits = exits;
        this.session = session;
        this.position = position;
        this.runtime = runtime;
        this.runState = runState;
        this.currentReturn = currentReturn;
        this.peeks = peeks;
        this.newExits = newExits;
        this.frontDeparture = frontDeparture;
    }
}
