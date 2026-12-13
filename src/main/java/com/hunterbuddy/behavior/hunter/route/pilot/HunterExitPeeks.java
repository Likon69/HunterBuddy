package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

final class HunterExitPeeks {
    private final HunterExitRegistry exits;
    private final HunterForkExits forks;
    private final HunterPilotPosition position;
    private final HunterRouteRuntime runtime;
    private final HunterRunState runState;
    private final HunterRouteSession session;
    private final HunterCurrentReturn currentReturn;
    private final HunterNewExits newExits;
    private final HunterFrontDeparture frontDeparture;

    private final Set<String> peekedExits = new HashSet<>();
    private final Set<String> peekBranches = new HashSet<>();
    private Peek peek;
    private long areaRevision;

    void refreshArea() {
        if (areaRevision == session.areaRevision()) return;
        areaRevision = session.areaRevision();
        peekedExits.clear();
        peekBranches.clear();
    }

    record Peek(String exit, String front, long started, String result, boolean received, int newExits) {
        boolean back() { return result != null; }
        String target() { return back() ? front : exit; }
        Peek returnToFront(String kind, boolean loaded, int discovered) { return new Peek(exit, front, started, kind, loaded, discovered); }
    }

    Peek current() { return peek; }
    boolean wasPeeked(String id) { return peekedExits.contains(id); }
    boolean retainsBranch(String id) { return peekBranches.contains(id); }
    void retainBranch(String id) { peekBranches.add(id); }
    void forgetBranch(String id) { peekBranches.remove(id); }
    void clear() { peek = null; }

    void reset() {
        peekedExits.clear();
        peekBranches.clear();
        peek = null;
    }

    void begin(String exit, String front, long tick) {
        peek = new Peek(exit, front, tick, null, false, 0);
        peekedExits.add(exit);
    }

    void returnToFront(String kind, boolean received, int discovered) {
        peek = peek.returnToFront(kind, received, discovered);
    }

    void noteExitAtOnce(HunterExit exit) {
        if (!frontDeparture.active() || current() != null) return;
        begin(exit.id(), frontDeparture.front(), runState.clockTick());
        runtime.log("EXITS_AT_ONCE left=" + frontDeparture.front() + " to=" + exit.id());
        runtime.log("PEEK_BEGIN id=" + exit.id() + " from=" + frontDeparture.front());
    }

    boolean finishPeek(HunterFrontPath.Found result, HunterExit exit, long here) {
        if (result.outcome() != HunterFrontPath.Outcome.FRONT && result.outcome() != HunterFrontPath.Outcome.REACH
            && result.outcome() != HunterFrontPath.Outcome.DEAD_END && result.outcome() != HunterFrontPath.Outcome.CLOSED) {
            abort("search-" + result.outcome().name().toLowerCase(Locale.ROOT));
            return false;
        }
        Optional<HunterExit> front = exits.byId(current().front()).filter(HunterExit::open);
        if (front.isEmpty()) {
            abort("exit-unavailable");
            return false;
        }
        boolean mixed = exits.mixed(exit);
        boolean received = !mixed && exit.cells().stream().allMatch(position::explored);
        if (received) exits.close(exit.id(), "peek-received");
        else if (mixed ? exit.cells().stream().noneMatch(position::touchesUnreceived)
            : session.area() != null && exit.cells().stream().anyMatch(position::areaLimited)) exits.noteInspected(exit);
        else {
            retainBranch(exit.id());
            exits.release(exit.id());
        }
        int discovered = forks.registerBeyond(session.dimension(), result, exit, front.get(), here);
        String kind = received && discovered == 0 ? "zone" : "branch";
        returnToFront(kind, received, discovered);
        newExits.clear();
        currentReturn.end("peek-inspected");
        return true;
    }

    void abort(String reason) {
        if (current() == null) return;
        runtime.log("PEEK_ABORT id=" + current().exit() + " reason=" + reason + " ticks=" + (runState.clockTick() - current().started()));
        clear();
        newExits.clear();
        currentReturn.end("peek-aborted");
    }

    boolean reserves(HunterExit exit) {
        return exit.id().equals(frontDeparture.front()) || retainsBranch(exit.id())
            || current() != null && (exit.id().equals(current().exit()) || exit.id().equals(current().front()));
    }

    HunterExitPeeks(HunterExitRegistry exits, HunterForkExits forks, HunterPilotPosition position, HunterRouteRuntime runtime, HunterRunState runState, HunterRouteSession session, HunterCurrentReturn currentReturn, HunterNewExits newExits, HunterFrontDeparture frontDeparture) {
        this.exits = exits;
        this.forks = forks;
        this.position = position;
        this.runtime = runtime;
        this.runState = runState;
        this.session = session;
        this.currentReturn = currentReturn;
        this.newExits = newExits;
        this.frontDeparture = frontDeparture;
    }
}
