package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.route.orders.HunterOrderState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.orders.HunterPilotOrders;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterContinueBeyond;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExitRegistry;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterReturnPick;

final class HunterCurrentReturn {
    private final HunterRouteRuntime runtime;
    private final HunterPilotOrders orders;
    private final HunterExitRegistry exits;
    private final HunterPilotPosition position;
    private final HunterTrailHeadings headings;
    private final HunterReturnWhy why;
    private final HunterTurnBacks turnBacks;

    private String exit;
    private String screenReason;
    private String foundFrontExit;

    String id() { return exit; }

    String reason() { return screenReason; }

    boolean active() { return exit != null; }

    boolean repeated() { return exit != null && exit.equals(foundFrontExit); }

    void noteFrontFound() { foundFrontExit = exit; }

    void begin(HunterReturnPick.Pick pick) {
        HunterExit target = pick.exit();
        if (target.id().equals(exit)) return;
        exit = target.id();
        orders.leaveFront(target.id());
        runtime.log(why.text());
        screenReason = why.screen();
        turnBacks.note(HunterPilotCourse.cellOf(position.point()), screenReason, java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
        runtime.log("RETURN_BEGIN exit=" + target.id() + " attach=" + HunterExitRegistry.text(target.attach()) + " path=" + pick.path().size()
            + " reason=" + (target.id().equals(orders.requestedExit()) ? "order" : why.cause()) + " heading="
                + HunterContinueBeyond.degrees(HunterPilotCourse.cellOf(position.point()), pick.path(), headings.midView(), headings.carriedHeading())
            + " near=" + why.census().view() + " far=" + why.census().far());
        noteKept(target);
    }

    void end(String reason) {
        if (exit == null) return;
        runtime.log("RETURN_END exit=" + exit + " reason=" + reason);
        if (exit.equals(orders.requestedExit())) orders.finishOrder(exit, "reached".equals(reason) || "exit-closed".equals(reason) ? HunterOrderState.DONE : HunterOrderState.REFUSED, reason);
        exit = null;
        screenReason = null;
    }

    private void noteKept(HunterExit target) {
        target.cells().stream().filter(position::touchesUnreceived).findFirst().ifPresent(cell -> exits.keep(target, cell));
    }

    HunterCurrentReturn(HunterRouteRuntime runtime, HunterPilotOrders orders, HunterExitRegistry exits, HunterPilotPosition position,
                        HunterTrailHeadings headings, HunterReturnWhy why, HunterTurnBacks turnBacks) {
        this.runtime = runtime;
        this.orders = orders;
        this.exits = exits;
        this.position = position;
        this.headings = headings;
        this.why = why;
        this.turnBacks = turnBacks;
    }
}
