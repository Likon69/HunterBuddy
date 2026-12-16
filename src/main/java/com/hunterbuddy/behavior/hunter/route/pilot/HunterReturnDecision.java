package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.branches.HunterAreaTransit;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotCrossingOrders;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterContinueBeyond;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitReturn;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterForkExits;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterReturnPick;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterKnownFollow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongPredicate;

final class HunterReturnDecision {
    private final HunterPilotPosition position;
    private final HunterPilotGoals goalsRun;
    private final HunterExitRegistry exits;
    private final HunterForkExits forks;
    private final HunterRouteRuntime runtime;
    private final HunterRouteSession session;
    private final HunterNavigation navigation;
    private final HunterPlayerView player;
    private final HunterBranchRun branch;
    private final HunterSettings settings;
    private final HunterRunState runState;
    private final HunterKnownFollow known;
    private final HunterReturnWhy why;
    private final HunterCurrentReturn current;
    private final HunterExitPeeks peeks;
    private final HunterExitArrival arrival;
    private final HunterNewExits newExits;
    private final HunterFrontDeparture frontDeparture;
    private final HunterTrailHeadings headings;
    private final HunterPilotOrders orders;
    private final HunterPilotCrossingOrders crossingOrders;
    private final HunterReturnPick onwardPicker;
    private final HunterReturnPick returnPicker;
    private final HunterRestoredExits restoredExits;
    private final HunterContinueBeyond beyond;
    private long areaRevision;
    private final HunterReturnPass pass = new HunterReturnPass();
    private final HunterLastFront lastFront = new HunterLastFront();
    private final HunterTrailAheadWatch trailAhead;
    private final HunterOrderArrivalLog arrivalLog;
    private final HunterBehindFront behindFront;
    private final HunterOtherSideEnd otherSideEnd;
    private final HunterTrailRecon recon;

    record AreaTarget(HunterExit exit, long cell) {}

    private record ReturnStart(String orderId, boolean arrived, boolean keptArrival) {}

    private HunterExitReturn.Terrain returnTerrain() {
        Set<Long> remembered = new HashSet<>();
        exits.open(session.dimension()).forEach(exit -> { remembered.addAll(exit.fragment()); remembered.addAll(exit.cells()); remembered.addAll(exit.backbone()); });
        return new HunterExitReturn.Terrain() {
            @Override public boolean known(long cell) { return remembered.contains(cell) || position.grid().wasFlown(cell); }
            @Override public boolean step(long from, long cell) {
                return !navigation.trailExclusions().forbidden(cell) && navigation.trailExclusions().allowedStep(from, cell); }
        };
    }

    HunterFrontPath.Found settle(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        if (areaRevision != session.areaRevision()) refreshArea();
        return pass.run(() -> settleOnce(result, here, terrain));
    }

    private void refreshArea() {
        areaRevision = session.areaRevision();
        pass.clearRefusals();
        onwardPicker.forget();
        returnPicker.forget();
        peeks.refreshArea();
        if (session.area() == null) return;
        if (peeks.current() != null && (outside(peeks.current().exit()) || outside(peeks.current().front()))) peeks.abort("outside-area");
        if (current.active() && outside(current.id())) current.end("outside-area");
    }

    private boolean outside(String id) {
        return exits.byId(id).filter(exit -> !exits.inArea(exit)).isPresent();
    }

    private HunterFrontPath.Found settleOnce(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        if (result.outcome() == HunterFrontPath.Outcome.FRONT) known.frontFound();
        if (peeks.current() != null) {
            Optional<HunterExit> target = exits.byId(peeks.current().target()).filter(HunterExit::open);
            if (target.isEmpty()) {
                peeks.abort("exit-unavailable");
                return HunterFrontPath.NOWHERE;
            }
            if (!arrival.within(target.get(), here)) return returnTo(result, here, terrain, "peek");
            if (!peeks.current().back()) {
                if (!peeks.finishPeek(result, target.get(), here)) return HunterFrontPath.NOWHERE;
                return returnTo(result, here, terrain, "peek");
            }
            arrival.arrive(target.get());
        }
        boolean reaching = result.outcome() == HunterFrontPath.Outcome.FRONT || result.outcome() == HunterFrontPath.Outcome.REACH;
        boolean returnKept = keepsReturn(result);
        lastFront.noteSearch(result.outcome() == HunterFrontPath.Outcome.CLOSED || result.outcome() == HunterFrontPath.Outcome.DEAD_END, runState.clockTick());
        if (result.outcome() == HunterFrontPath.Outcome.FRONT && !returnKept) {
            lastFront.note(result.path().getLast());
            recon.follow(here, terrain.windowRadius());
        }
        if (reaching && !returnKept) endFoundReturn(result);
        if (reaching || !result.others().isEmpty()) {
            Set<String> before = settings.exitsAtOnce() && reaching && !current.active()
                ? exits.snapshot().stream().map(HunterExit::id).collect(java.util.stream.Collectors.toSet()) : null;
            forks.register(session.dimension(), result);
            if (before != null) exits.open(session.dimension()).stream().map(HunterExit::id).filter(id -> !before.contains(id)).forEach(newExits::note);
            arrival.closeReceived();
        }
        if (orders.forcedActive() && !current.active() && !frontDeparture.active() && peeks.current() == null) {
            HunterFrontPath.Found departure = reaching && !result.path().isEmpty() ? forcedDeparture(result, here, terrain) : returnTo(result, here, terrain, "order");
            if (departure != result) return departure;
        }
        if (settings.exitsAtOnce() && reaching && !current.active() && !frontDeparture.active() && !result.path().isEmpty()) {
            HunterFrontPath.Found departure = exitAtOnce(result, here, terrain);
            if (departure != result) return departure;
        }
        if (returnKept) return returnTo(result, here, terrain, "kept");
        if (result.outcome() == HunterFrontPath.Outcome.DEAD_END) return deadEnd(result, here, terrain);
        if (result.outcome() != HunterFrontPath.Outcome.CLOSED) return result;
        return awaitingEndConfirmation() ? HunterFrontPath.NOWHERE : returnTo(result, here, terrain, "closed");
    }

    private boolean awaitingEndConfirmation() {
        return unforced() && !lastFront.closedFor(runState.clockTick(), settings.integer("trail-end-confirm-ticks"));
    }

    boolean closedSeen() { return unforced() && lastFront.closedSeen(); }

    private boolean unforced() { return !current.active() && peeks.current() == null && !orders.forcedActive(); }

    private HunterFrontPath.Found forcedDeparture(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        orders.departFront(forks.registerFront(session.dimension(), result, here, forks.frontCells(result)));
        return returnTo(result, here, terrain, "order");
    }

    private HunterFrontPath.Found exitAtOnce(HunterFrontPath.Found result, long here, HunterFrontTerrain terrain) {
        List<Long> front = forks.frontCells(result);
        boolean other = exits.open(session.dimension()).stream().anyMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit) && !exit.overlaps(front));
        if (!other) return result;
        String left = forks.registerFront(session.dimension(), result, here, front);
        if (left == null) return result;
        frontDeparture.noteLeft(left);
        if (exits.open(session.dimension()).stream().noneMatch(exit -> exit.status() == HunterExit.Status.EXPLORE && earlyExit(exit))) return result;
        return frontDeparture.during(left, () -> returnTo(result, here, terrain, "closed"));
    }

    private boolean earlyExit(HunterExit exit) {
        return newExits.contains(exit.id()) && !frontDeparture.left(exit.id()) && !peeks.wasPeeked(exit.id());
    }

    private boolean keepsReturn(HunterFrontPath.Found result) {
        return current.active() && (result.outcome() == HunterFrontPath.Outcome.REACH
            || result.outcome() == HunterFrontPath.Outcome.FRONT && (current.id().equals(orders.requestedExit()) || lastFront.same(result.path().getLast()) || current.repeated()));
    }

    private void endFoundReturn(HunterFrontPath.Found result) {
        boolean frontFound = result.outcome() == HunterFrontPath.Outcome.FRONT;
        boolean returnEnded = frontFound && current.active();
        if (current.active()) newExits.clear();
        if (returnEnded) current.noteFrontFound();
        current.end(frontFound ? "front-found" : "reach-found");
    }

    private HunterFrontPath.Found deadEnd(HunterFrontPath.Found found, long here, HunterFrontTerrain terrain) {
        long end = found.path().getLast();
        if (!goalsRun.isReached(end) && HunterFrontPath.cellsApart(end, here) > arrival.marginCells() && goalsRun.reachable(found, terrain, goalsRun::unavailable)) return found;
        if (awaitingEndConfirmation()) return HunterFrontPath.NOWHERE;
        goalsRun.noteReached(end);
        return returnTo(new HunterFrontPath.Found(HunterFrontPath.Outcome.CLOSED, List.of(), false, found.others(), found.census()), here, terrain, "dead-end");
    }

    private HunterFrontPath.Found returnTo(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain, String cause) {
        Optional<HunterFrontPath.Found> probe = reconnoitres(cause) ? recon.advance(here, terrain) : Optional.empty();
        if (probe.isPresent()) return probe.get();
        ReturnStart start = prepare(closed, here, cause);
        Optional<HunterFrontPath.Found> answer = arrivalAnswer(closed, here, terrain, cause, start);
        if (answer.isPresent()) return answer.get();
        if (session.area() != null && unforced() && !frontDeparture.active()
            && !crossingOrders.active() && closed.outcome() == HunterFrontPath.Outcome.CLOSED) {
            return new HunterFrontPath.Found(closed.outcome(), closed.path(), closed.tie(), List.of(), closed.census(), closed.sections());
        }
        HunterContinueBeyond.Continuation ahead = continuation(closed, here);
        Optional<HunterReturnPick.Pick> onward = ahead.exits().isEmpty() ? Optional.empty() : timedPick(onwardPicker, ahead.exits(), here);
        if (session.area() != null && onwardPicker.pending()) {
            if (!ahead.exits().isEmpty()) return HunterFrontPath.NOWHERE;
            onwardPicker.forget();
        }
        why.ahead(ahead.exits().size(), onward.isPresent());
        Optional<HunterFrontPath.Found> waiting = keepFlyingAhead(here, cause, onwardAhead(onward.isPresent(), ahead.behind()));
        if (waiting.isPresent()) return waiting.get();
        trailAhead.clearLogged();
        if (onward.isPresent()) return follow(onward.get(), closed, here, terrain);
        Optional<HunterFrontPath.Found> behind = behindFront.take(closed, here, terrain, cause);
        return behind.isPresent() ? behind.get() : pickReturn(closed, here, terrain);
    }

    boolean watchReturn(long here) {
        return current.active() && !current.id().equals(orders.requestedExit()) && arrival.watch(here);
    }

    private ReturnStart prepare(HunterFrontPath.Found closed, long here, String cause) {
        why.begin(cause, closed.census(), pass.depth(), current.active(), frontDeparture.active(), peeks.current() != null, orders.forcedActive(), crossingOrders.active());
        why.midView(headings.midView());
        String orderId = current.id();
        boolean wasOrder = current.active() && current.id().equals(orders.requestedExit());
        arrival.reachExit(here);
        boolean arrived = wasOrder && !current.active();
        boolean keptArrival = "kept".equals(cause) && orderId != null && !wasOrder && !current.active();
        if (!current.active()) arrival.closeReached(here);
        arrival.closeReceived();
        if (current.active() && exits.byId(current.id()).filter(HunterExit::open).isEmpty()) current.end("exit-closed");
        pass.restartSkips();
        pass.releaseRefusals(here);
        if (!areaReturnPending()) {
            onwardPicker.forget();
            returnPicker.forget();
        }
        if (frontDeparture.active() && (peeks.current() == null || !peeks.current().back())) pass.skip(frontDeparture.front());
        why.arrival(arrived, keptArrival, current.active());
        if (session.area() != null && pass.depth() == 1) logAreaReturn(exits.open(session.dimension()).size());
        return new ReturnStart(orderId, arrived, keptArrival);
    }

    private Optional<HunterFrontPath.Found> arrivalAnswer(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain, String cause, ReturnStart start) {
        String orderId = start.orderId();
        boolean arrived = start.arrived();
        boolean keptArrival = start.keptArrival();
        Optional<HunterFrontPath.Found> following = followKnown(here, terrain, cause, arrived);
        if (following.isPresent()) {
            if (arrived) runtime.log("ORDER_ARRIVAL used=known angle=" + arrivalLog.branchAngle(following.get(), here));
            return Optional.of(following.get());
        }
        why.known(known.stopped());
        if (arrived && known.stopped().equals("already-followed")) orders.noteOrder(orderId, HunterOrderState.DONE, "branch already followed this session");
        if (arrived) {
            boolean reaching = closed.outcome() == HunterFrontPath.Outcome.FRONT || closed.outcome() == HunterFrontPath.Outcome.REACH;
            String angle = arrivalLog.branchAngle(closed, here);
            runtime.log("ORDER_ARRIVAL used=" + (reaching ? "front" : "fallback") + " angle=" + angle);
            if (reaching && !closed.path().isEmpty()) runtime.log("ORDER_FRONTS view=" + closed.census().view() + " angles=" + arrivalLog.frontAngles(closed, here));
            if (reaching) return Optional.of(closed);
        }
        if (keptArrival && reaching(closed)) {
            runtime.log("KEPT_ARRIVAL used=" + (closed.outcome() == HunterFrontPath.Outcome.FRONT ? "front" : "reach"));
            return Optional.of(closed);
        }
        return Optional.empty();
    }

    static boolean onwardAhead(boolean onwardPicked, boolean behind) { return onwardPicked && !behind; }

    private Optional<HunterFrontPath.Found> keepFlyingAhead(long here, String cause, boolean onwardAhead) {
        if (!onwardAhead && cause.equals("closed") && unknownAhead(known.stopped()) && !goalsRun.keptDestinationReached()) {
            long unknown = trailAhead.unknown(here);
            why.gap(unknown);
            if (trailAhead.continues(unknown, here, "unknown-ahead")) {
                runtime.log("KNOWN_STOP reason=" + known.stopped() + " continued=true unknown=" + unknown);
                return Optional.of(HunterFrontPath.NOWHERE);
            }
        }
        boolean gliding = position.gliding();
        why.gliding(gliding);
        if (!onwardAhead && gliding && returnsWhileTrailContinues(cause) && !goalsRun.keptDestinationReached()) {
            long trail = trailAhead.unflownTrail(here);
            why.trail(trail);
            if (trailAhead.continues(trail, here, cause)) return Optional.of(HunterFrontPath.NOWHERE);
        }
        return Optional.empty();
    }

    private static boolean unknownAhead(String stopped) { return stopped.equals("gap") || stopped.equals("off-branch"); }

    private static boolean reaching(HunterFrontPath.Found result) {
        return (result.outcome() == HunterFrontPath.Outcome.FRONT || result.outcome() == HunterFrontPath.Outcome.REACH) && !result.path().isEmpty();
    }

    private List<HunterExit> returnTargets(List<HunterExit> open) {
        if (session.area() == null) return open;
        return open.stream().map(exit -> exits.target(exit, position::touchesUnreceived)).toList();
    }

    private Optional<HunterReturnPick.Pick> timedPick(HunterReturnPick picker, List<HunterExit> targets, long here) {
        long started = System.nanoTime();
        Optional<HunterReturnPick.Pick> pick = picker.pick(returnTargets(targets), current.id(), here, returnTerrain());
        if (orders.forcedActive()) runState.noteTiming(HunterMeasurements::pick, System.nanoTime() - started);
        return pick;
    }

    private Optional<HunterFrontPath.Found> followKnown(long here, HunterFrontTerrain terrain, String cause, boolean arrived) {
        if (current.active() || peeks.current() != null || orders.forcedActive() || crossingOrders.active() || !arrived && !"closed".equals(cause) && !"dead-end".equals(cause)) {
            known.clearStopped();
            return Optional.empty();
        }
        return known.plan(position.grid().trailMap(), terrain, here, HunterTrailFronts.radius(position.grid(), player.viewDistance()),
            plan -> goalsRun.reachable(plan, terrain, goalsRun::unavailable));
    }

    private HunterContinueBeyond.Continuation continuation(HunterFrontPath.Found closed, long here) {
        if (current.active() || peeks.current() != null || orders.forcedActive()) return HunterContinueBeyond.Continuation.NONE;
        return beyond.narrow(forks.groups(closed), openExits().stream().filter(exit -> !exit.id().equals(orders.departedFront())).toList(), here,
            branch.missionHeading(), headings.branchTangent(), position.grid().trailMap().followedHeading(), branch.acquisitionHeading(), headings.midView(), position.grid()::wasFlown);
    }

    private boolean reconnoitres(String cause) {
        return returnsWhileTrailContinues(cause) && !frontDeparture.active() && !crossingOrders.active();
    }

    private boolean returnsWhileTrailContinues(String cause) {
        return !current.active() && peeks.current() == null && !orders.forcedActive() && ("closed".equals(cause) || "dead-end".equals(cause));
    }

    private HunterFrontPath.Found pickReturn(HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        if (session.area() == null && otherSideEnd.reached(closed)) return closed;
        List<HunterExit> open = openExits();
        why.candidates(open.size());
        Optional<HunterReturnPick.Pick> pick = timedPick(returnPicker, open, here);
        if (pick.isPresent()) return follow(pick.get(), closed, here, terrain);
        if (returnPicker.pending()) return session.area() == null ? closed : HunterFrontPath.NOWHERE;
        if (peeks.current() != null) {
            peeks.abort("no-path");
            return HunterFrontPath.NOWHERE;
        }
        if (!current.active()) {
            if (orders.forcedActive() && exits.byId(orders.requestedExit()).filter(exits::inArea).filter(HunterExitRegistry::user).isPresent()) {
                orders.flyDirectToUserPoint();
                return closed;
            }
            if (orders.forcedActive()) orders.finishOrder(orders.requestedExit(), HunterOrderState.REFUSED, "no flown path to this point yet");
            return exhausted(closed);
        }
        pass.skip(current.id());
        current.end("no-path");
        return pickReturn(closed, here, terrain);
    }

    private HunterFrontPath.Found exhausted(HunterFrontPath.Found closed) {
        if (!closed.others().isEmpty()) runtime.log("RETURN_ALL_REFUSED open=" + exits.open(session.dimension()).size() + " far=" + closed.census().far());
        if (session.area() != null && closed.outcome() == HunterFrontPath.Outcome.CLOSED && !closed.others().isEmpty())
            return new HunterFrontPath.Found(closed.outcome(), closed.path(), closed.tie(), List.of(), closed.census(), closed.sections());
        return closed;
    }

    private HunterFrontPath.Found follow(HunterReturnPick.Pick pick, HunterFrontPath.Found closed, long here, HunterFrontTerrain terrain) {
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.RETURN, pick.path(), false, List.of(), HunterFrontPath.NONE);
        if (goalsRun.reachable(plan, terrain, goalsRun::unavailable)) {
            current.begin(pick);
            peeks.noteExitAtOnce(pick.exit());
            if (peeks.current() != null && arrival.within(pick.exit(), here)) {
                pass.arrive(pick.exit().id());
                arrival.arrive(pick.exit());
                return settle(HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), branch.acquisitionHeading()), here, terrain);
            }
            return plan;
        }
        if (arrival.within(pick.exit(), here)) {
            peeks.noteExitAtOnce(pick.exit());
            pass.arrive(pick.exit().id());
            arrival.arrive(pick.exit());
            return settle(HunterFrontPath.search(terrain, here, goalsRun.producedGoal(), branch.acquisitionHeading()), here, terrain);
        }
        runtime.log("RETURN_REFUSED exit=" + pick.exit().id() + " reason=no-goal");
        if (peeks.current() != null) {
            peeks.abort("no-goal");
            return HunterFrontPath.NOWHERE;
        }
        pass.skip(pick.exit().id());
        pass.refuse(pick.exit().id(), here, terrain.windowRadius());
        current.end("no-goal");
        return pickReturn(closed, here, terrain);
    }

    private List<HunterExit> openExits() {
        long here = HunterCell.key(navigation.x(), navigation.z());
        if (orders.forcedActive()) return exits.open(session.dimension()).stream().filter(exit -> exit.id().equals(orders.requestedExit())
            && !pass.skipped(exit.id()) && !pass.refused(exit.id(), here)).toList();
        return restoredExits.withoutRestored(exits.open(session.dimension()), session.area() != null || branch.followedInSession() || known.hasFollowed(), session.stateRestored()).stream().filter(exit -> !pass.skipped(exit.id()) && !pass.refused(exit.id(), here) && !HunterExitRegistry.user(exit))
            .filter(exit -> !arrivedThisPass(exit))
            .filter(exit -> peeks.current() != null ? exit.id().equals(peeks.current().target()) : !frontDeparture.active() || earlyExit(exit)).toList();
    }

    boolean areaReturnPending() {
        return session.area() != null && (onwardPicker.pending() || returnPicker.pending());
    }

    List<HunterExit> areaExits() {
        return restoredExits.withoutRestored(exits.open(session.dimension()), true, session.stateRestored()).stream()
            .filter(exit -> exit.status() == HunterExit.Status.EXPLORE && !HunterExitRegistry.user(exit)).toList();
    }

    private List<HunterExit> eligibleAreaExits(HunterRoute route) {
        if (areaRevision != session.areaRevision()) refreshArea();
        return areaExits().stream().filter(exit -> exits.available(exit) && !route.choice().areaTransitFailed(transitId(exit))).toList();
    }

    private AreaTarget nearestAreaExit(HunterRoute route, long here, List<HunterExit> candidates) {
        return nearestAreaTarget(returnTargets(candidates), here,
            cell -> route.choice().areaTargetFailed(cell) || navigation.trailExclusions().forbidden(cell));
    }

    boolean areaExitReachable(HunterRoute route, long here) {
        return nearestAreaExit(route, here, eligibleAreaExits(route)) != null;
    }

    HunterFrontier nextAreaExit(HunterRoute route, long here) {
        AreaTarget next = nearestAreaExit(route, here, eligibleAreaExits(route));
        return next == null || next.cell() == here ? null : areaTransit(next, here);
    }

    private HunterFrontier areaTransit(AreaTarget next, long here) { return areaTransit(transitId(next.exit()), next.cell(), here); }

    private HunterFrontier areaTransit(String id, long target, long here) {
        double heading = Math.atan2(HunterCell.z(target) - HunterCell.z(here), HunterCell.x(target) - HunterCell.x(here));
        return new HunterFrontier(id, "", "", target, heading, 0, player.epochMs());
    }

    NodeResult resumeAreaReturn(HunterRoute route, TickContext ctx, long here, HunterAreaMission mission, boolean frontiersReady) {
        var candidates = eligibleAreaExits(route);
        AreaTarget next = nearestAreaExit(route, here, candidates);
        if (next == null) {
            HunterFrontier entry = !route.choice().unreachableInArea().isEmpty() || !frontiersReady && route.choice().areaSelectionExpired() ? areaEntry(here) : null;
            if (entry == null || route.choice().areaTransitFailed(entry.id())) return mission.confirm(route, areaExits(), frontiersReady);
            HunterAreaTransit.start(route, entry, ctx);
            return Success.INSTANCE;
        }
        logAreaReturn(candidates.size());
        long target = next.cell();
        if (here == target && inspectAreaExit(next.exit(), here)) {
            if (exits.available(next.exit())) route.choice().failAreaTransit(transitId(next.exit()));
            return mission.waiting("inspecting area exit");
        }
        HunterAreaTransit.start(route, areaTransit(next, here), ctx);
        return Success.INSTANCE;
    }

    private HunterFrontier areaEntry(long here) {
        if (!session.outsideArea(session.dimension(), here)) return null;
        var bounds = session.area().bounds();
        var exclusions = navigation.trailExclusions();
        long nearest = here;
        long distance = Long.MAX_VALUE;
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
            boolean side = x == bounds.minX() || x == bounds.maxX();
            for (int z = bounds.minZ(); z <= bounds.maxZ(); z += side ? 1 : Math.max(1, bounds.maxZ() - bounds.minZ())) {
                long cell = HunterCell.key(x, z);
                long dx = x - HunterCell.x(here), dz = z - HunterCell.z(here);
                long apart = dx * dx + dz * dz;
                if (apart >= distance || exclusions.forbidden(cell)) continue;
                nearest = cell;
                distance = apart;
            }
        }
        return distance == Long.MAX_VALUE ? null : areaTransit(HunterFrontier.areaExitId("entry:" + nearest), nearest, here);
    }

    static AreaTarget nearestAreaTarget(List<HunterExit> exits, long here, LongPredicate forbidden) {
        AreaTarget nearest = null;
        int distance = Integer.MAX_VALUE;
        for (HunterExit exit : exits) {
            for (long cell : exit.cells()) {
                int apart = HunterFrontPath.cellsApart(here, cell);
                if (apart >= distance || forbidden.test(cell)) continue;
                nearest = new AreaTarget(exit, cell);
                distance = apart;
            }
        }
        return nearest;
    }

    static String transitId(HunterExit exit) { return HunterFrontier.areaExitId(exit.id()); }

    private void logAreaReturn(int eligible) {
        int outside = exits.outside(session.dimension());
        HunterMapOrders.areaCounts(runtime.world().server(), session.area(), eligible, outside);
        runtime.log("AREA_RETURN eligible=" + eligible + " outside=" + outside);
    }

    private boolean inspectAreaExit(HunterExit exit, long here) {
        if (!arrival.within(exit, here)) return false;
        if (peeks.current() != null) peeks.abort("area-inspection");
        arrival.arrive(exit);
        return true;
    }

    private boolean arrivedThisPass(HunterExit exit) {
        if (!pass.arrived(exit.id())) return false;
        if (pass.noteSkipLogged(exit.id())) runtime.log("EXIT_ARRIVED_SKIP exit=" + exit.id());
        return true;
    }

    HunterReturnDecision(HunterPilotPosition position, HunterPilotGoals goalsRun, HunterExitRegistry exits, HunterForkExits forks,
                         HunterRouteRuntime runtime, HunterRouteSession session, HunterNavigation navigation, HunterPlayerView player,
                         HunterBranchRun branch, HunterSettings settings, HunterRunState runState, HunterKnownFollow known, HunterReturnWhy why,
                         HunterCurrentReturn current, HunterExitPeeks peeks, HunterNewExits newExits, HunterFrontDeparture frontDeparture,
                         HunterTrailHeadings headings, HunterPilotOrders orders, HunterPilotCrossingOrders crossingOrders, HunterPassageZones passageZones) {
        this.position = position;
        this.goalsRun = goalsRun;
        this.exits = exits;
        this.forks = forks;
        this.runtime = runtime;
        this.session = session;
        this.navigation = navigation;
        this.player = player;
        this.branch = branch;
        this.settings = settings;
        this.runState = runState;
        this.known = known;
        this.why = why;
        this.current = current;
        this.peeks = peeks;
        this.newExits = newExits;
        this.frontDeparture = frontDeparture;
        this.headings = headings;
        this.orders = orders;
        this.crossingOrders = crossingOrders;
        arrival = new HunterExitArrival(exits, session, position, runtime, runState, current, peeks, newExits, frontDeparture, player, pass, goalsRun);
        onwardPicker = new HunterReturnPick(runtime::log, exits::available);
        returnPicker = new HunterReturnPick(runtime::log, exits::available);
        restoredExits = new HunterRestoredExits(message -> runtime.log(message));
        beyond = new HunterContinueBeyond(message -> runtime.log(message));
        trailAhead = new HunterTrailAheadWatch(headings, branch, navigation, position, session, runState, runtime);
        arrivalLog = new HunterOrderArrivalLog(position, branch, player, exits, orders);
        otherSideEnd = new HunterOtherSideEnd(session, passageZones, orders, current, peeks, why, exits, runtime);
        behindFront = new HunterBehindFront(current, peeks, orders, frontDeparture, goalsRun, why, runtime);
        recon = new HunterTrailRecon(navigation, session, position, runState, runtime);
    }
}
