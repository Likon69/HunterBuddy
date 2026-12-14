package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;

final class HunterExitArrival {
    private static final long PROGRESS_TICKS = 100;
    private final HunterExitRegistry exits;
    private final HunterRouteSession session;
    private final HunterPilotPosition position;
    private final HunterRouteRuntime runtime;
    private final HunterRunState runState;
    private final HunterCurrentReturn currentReturn;
    private final HunterExitPeeks peeks;
    private final java.util.Map<String, String> keptNotes = new java.util.HashMap<>();
    private final HunterNewExits newExits;
    private final HunterFrontDeparture frontDeparture;
    private final HunterPlayerView player;
    private final HunterReturnPass pass;
    private final HunterPilotGoals goals;
    private final HunterStallClock stall = new HunterStallClock();
    private final HunterStallClock advance = new HunterStallClock();
    private String stalledFor;
    private long progressNotedAt = Long.MIN_VALUE / 2;

    void reachExit(long here) {
        if (!currentReturn.active()) {
            stall.reset();
            advance.reset();
            stalledFor = null;
            return;
        }
        if (!currentReturn.id().equals(stalledFor)) {
            stall.reset();
            advance.reset();
            stalledFor = currentReturn.id();
        }
        exits.byId(currentReturn.id()).filter(HunterExit::open).ifPresent(exit -> {
            if (within(exit, here)) arrive(exit);
            else checkStall(exit, here);
        });
    }

    private void checkStall(HunterExit exit, long here) {
        long distance = HunterFrontPath.cellsApart(here, exit.attach());
        boolean advancing = !advance.noProgress(currentReturn.remaining(), runState.clockTick());
        if (!stall.noProgress(distance, runState.clockTick()) || position.grid() == null) return;
        int view = HunterTrailFronts.radius(position.grid(), player.viewDistance());
        if (distance <= view) arriveStalled(exit, here);
        else if (!advancing && peeks.current() == null && !currentReturn.ordered()) setAside(exit, here, view);
    }

    private void setAside(HunterExit exit, long here, int radius) {
        pass.refuse(exit.id(), here, radius);
        goals.releaseDestination();
        stall.reset();
        currentReturn.end("stalled-out-of-view");
    }

    private void arriveStalled(HunterExit exit, long here) {
        runtime.log("RETURN_STALLED_ARRIVED exit=" + exit.id() + " ticks=" + stall.idle(runState.clockTick()) + " distance=" + HunterFrontPath.cellsApart(here, exit.attach()) + " best=" + stall.best());
        stall.reset();
        arrive(exit);
    }

    boolean watch(long here) {
        reachExit(here);
        if (!currentReturn.active()) return true;
        noteProgress(here);
        return false;
    }

    private void noteProgress(long here) {
        long now = runState.clockTick();
        if (now - progressNotedAt < PROGRESS_TICKS) return;
        progressNotedAt = now;
        exits.byId(currentReturn.id()).ifPresent(exit -> {
            long distance = HunterFrontPath.cellsApart(here, exit.attach());
            stall.noProgress(distance, now);
            runtime.log("RETURN_PROGRESS exit=" + Integer.toHexString(exit.id().hashCode()) + " distance=" + distance + " best=" + stall.best() + " idleTicks=" + stall.idle(now)
                + " within=" + within(exit, here) + " margin=" + marginCells() + " nearestCell=" + exit.cells().stream().mapToInt(cell -> HunterFrontPath.cellsApart(cell, here)).min().orElse(-1)
                + " pos=" + player.feet().getX() + "," + player.feet().getY() + "," + player.feet().getZ());
        });
    }

    boolean within(HunterExit exit, long here) {
        if (exits.mixed(exit)) return exits.target(exit, position::touchesUnreceived).cells().stream()
            .anyMatch(cell -> HunterFrontPath.cellsApart(cell, here) <= marginCells());
        return HunterFrontPath.cellsApart(exit.attach(), here) <= marginCells() || exit.cells().stream().anyMatch(cell -> HunterFrontPath.cellsApart(cell, here) <= marginCells());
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
        if (canClose(exit) || HunterExitRegistry.user(exit)) exits.engage(exit.id());
        else if (!exits.mixed(exit) || exit.cells().stream().noneMatch(position::touchesUnreceived)) exits.noteInspected(exit);
        currentReturn.end("reached");
    }

    int marginCells() { return position.landingMarginCells(); }

    void closeReached(long here) {
        exits.open(session.dimension()).stream().filter(exit -> !peeks.reserves(exit)
            && !HunterExitRegistry.user(exit)).filter(exit -> exit.cells().contains(here))
            .filter(this::canClose).map(HunterExit::id).forEach(exits::close);
    }

    private boolean canClose(HunterExit exit) {
        return session.area() == null || !exits.mixed(exit) && exit.cells().stream().noneMatch(position::areaLimited);
    }

    void closeReceived() {
        for (HunterExit exit : exits.open(session.dimension())) {
            boolean reserved = peeks.reserves(exit);
            boolean user = HunterExitRegistry.user(exit);
            long unreceived = exit.cells().stream().filter(position::touchesUnreceived).count();
            if (!reserved && !user && unreceived == 0 && canClose(exit)) exits.close(exit.id(), "received");
            else noteKept(exit, reserved, user, unreceived);
        }
    }

    private void noteKept(HunterExit exit, boolean reserved, boolean user, long unreceived) {
        String signature = exit.status() + "/" + reserved + "/" + user + "/" + exit.cells().size() + "/" + unreceived;
        if (signature.equals(keptNotes.put(exit.id(), signature))) return;
        runtime.log("EXIT_OPEN_KEPT exit=" + Integer.toHexString(exit.id().hashCode()) + " status=" + exit.status() + " reservedByPeek=" + reserved
            + " user=" + user + " cells=" + exit.cells().size() + " cellsWithUnreceivedNeighbour=" + unreceived);
    }

    HunterExitArrival(HunterExitRegistry exits, HunterRouteSession session, HunterPilotPosition position, HunterRouteRuntime runtime, HunterRunState runState, HunterCurrentReturn currentReturn, HunterExitPeeks peeks, HunterNewExits newExits, HunterFrontDeparture frontDeparture, HunterPlayerView player, HunterReturnPass pass, HunterPilotGoals goals) {
        this.player = player;
        this.pass = pass;
        this.goals = goals;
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
