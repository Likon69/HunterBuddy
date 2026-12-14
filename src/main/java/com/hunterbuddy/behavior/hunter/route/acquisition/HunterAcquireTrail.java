package com.hunterbuddy.behavior.hunter.route.acquisition;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterArrivalModern;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterFrontierChosen;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.crossing.returns.HunterArrivalPortalKind;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSurfaceExit;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterFrontierWait;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterSecondGate;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.search.HunterNearestBranch;
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterBand;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterAcquireTrail extends Action {
    private static final int ARRIVAL_VIEW_WAIT_TICKS = 20 * 20;
    private static final int ARRIVAL_MIN_STAY_TICKS = 15 * 20;
    private static final double ARRIVAL_VIEW_LOADED_RATIO = 0.9;
    private int arrivalOldChunks;
    private boolean arrivalModernLogged;
    private String arrivalDecision;
    private int aboveKnownLogged;
    private boolean arrivalViewReady;
    private int arrivalTrails;
    private boolean surfaceDecided;
    private long arrivalWaitStarted;
    private boolean arrivalViewLogged;
    private boolean noReturnPortalLogged;
    private final HunterRoute route;
    private final HunterSecondGate frontierWait;

    public HunterAcquireTrail(HunterRoute route) {
        super("acquire-trail");
        this.route = route;
        frontierWait = new HunterSecondGate(route.runState()::clockTick);
        limit(budgetTicks(route));
    }

    public static int budgetTicks(HunterRoute route) {
        return route.settings().integer("acquire-seconds") * 20 + (route.acquisition().arrival() ? ARRIVAL_VIEW_WAIT_TICKS : 0);
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        route.acquisition().clearNoTrailResult();
        arrivalWaitStarted = ctx.tick();
        arrivalViewLogged = false;
        noReturnPortalLogged = false;
        arrivalOldChunks = 0;
        arrivalModernLogged = false;
        arrivalDecision = null;
        arrivalViewReady = false;
        arrivalTrails = 0;
        surfaceDecided = false;
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { route.acquisition().noteFrontierWait(false); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        route.acquisition().clearNoTrailResult();
        route.acquisition().noteFrontierWait(false);
        try {
            HunterGrid grid = route.runtime().regions().grid();
            if (grid == null || !route.session().memoryLoaded()) return waiting(ctx, "waiting for regional memory and perception");
            NodeResult arrival = awaitArrivalView(ctx, grid);
            if (arrival != null) return arrival;
            if (route.acquisition().arrival() && route.crossingRun().crossingHold().lookOnly()) {
                NodeResult looked = finishLook(ctx, grid);
                if (looked != null) return looked;
            }
            NodeResult acquired = acquireVisibleTrail(ctx, grid);
            if (acquired != null) return acquired;
            return acquireSavedFrontier(ctx);
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }



    private void followBand(long center, double direction, TickContext ctx) {
        aimBand(route, center, direction, ctx);
        noteTrailAfterCrossing();
        route.acquisition().markAcquired();
        route.runState().waiting(null, ctx.tick());
    }

    public static void acquireFront(HunterRoute route, HunterFrontPath.Found front, TickContext ctx) {
        aimBand(route, front.path().getFirst(), direction(front.path().getLast(), ctx), ctx);
        route.choice().forgetSavedFrontier();
        route.acquisition().markAcquired();
        route.runState().waiting(null, ctx.tick());
    }

    private static void aimBand(HunterRoute route, long center, double direction, TickContext ctx) {
        route.branchControl().selectBand(center, direction, route.pilot());
        route.branchControl().observeVisibleTrail(ctx, route.pilot());
        if (route.branch().modernTrail() != null) route.branch().followHeading(route.branch().modernTrail().steadyHeading());
        HunterMapView view = route.branch().modernTrail() == null ? null : route.branch().modernTrail().view();
        Long target = view == null ? null : view.target();
        route.movement().aim(target == null ? center : target, ctx);
    }

    private record ArrivalView(int seen, int total, int old, int generated, int trails) {
        boolean ready() { return seen >= total * ARRIVAL_VIEW_LOADED_RATIO; }
    }

    private ArrivalView arrivalView(HunterGrid grid) {
        int radius = Math.max(0, route.player().viewDistance() - 1);
        int seen = 0;
        int total = 0;
        int old = 0;
        int generated = 0;
        Set<String> trails = new HashSet<>();
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            int x = route.navigation().x() + dx;
            int z = route.navigation().z() + dz;
            total++;
            ChunkEra era = route.navigation().era(grid, route.session().dimension(), x, z);
            if (era == ChunkEra.OLD_112) old++;
            HunterCell cell = grid.cell(x, z);
            if (cell != null && cell.arrival() == HunterCell.Arrival.GEN) generated++;
            String owner = grid.trailMap().owner(HunterCell.key(x, z));
            if (owner != null) trails.add(owner);
            var point = new BlockPos(x * 16 + 8, route.player().feet().getY(), z * 16 + 8);
            if (route.player().loaded(point) && era != ChunkEra.UNSEEN) seen++;
        }
        return new ArrivalView(seen, total, old, generated, trails.size());
    }

    private void noteTrailAfterCrossing() {
        if (route.acquisition().arrival()) {
            route.crossingLearning().trailFoundAfterCrossing();
            decideSurfaceExit(HunterSurfaceExit.Target.BRANCHES, "segment");
        }
    }

    private boolean ordered() { return route.lineRun().lineToFly(); }

    private void decideSurfaceExit(HunterSurfaceExit.Target target, String path) {
        if (route.session().dimension() != HunterDimension.OVERWORLD || !route.acquisition().arrival() || surfaceDecided) return;
        surfaceDecided = true;
        HunterCrossingHold hold = route.crossingRun().crossingHold();
        HunterSurfaceExit.decide(route, HunterSurfaceExit.chosen(hold.lookOnly(), ordered(), hold.stayAfterUserCrossing(), target), "oldChunks=" + arrivalOldChunks + " path=" + path);
    }

    private HunterBand band(HunterGrid grid, double heading) {
        int vd = route.navigation().vd();
        int ahead = route.settings().integer("acquire-band-chunks");
        HunterBand center = route.navigation().center(grid, route.session().dimension(), route.navigation().x(), route.navigation().z(), heading, vd,
            route.navigation().tuning(), ChunkEra.OLD_112);
        if (center == null || route.navigation().distance(center.center()) > vd) return null;
        for (int step = 1; step <= ahead; step++) {
            long probe = route.navigation().ahead(center.center(), heading, step);
            if (route.navigation().center(grid, route.session().dimension(), HunterCell.x(probe), HunterCell.z(probe), heading, vd,
                route.navigation().tuning(), ChunkEra.OLD_112) == null) return null;
        }
        return center;
    }

    private HunterBand arrivalBand(HunterGrid grid) {
        HunterBand nearest = null;
        for (int step = 0; step < 16; step++) {
            HunterBand candidate = band(grid, step * Math.PI / 8);
            if (candidate != null && (nearest == null || route.navigation().distance(candidate.center()) < route.navigation().distance(nearest.center()))) nearest = candidate;
        }
        return nearest;
    }

    private static double direction(long cell, TickContext ctx) {
        return Math.atan2(HunterCell.z(cell) * 16.0 + 8 - ctx.sensors().z(), HunterCell.x(cell) * 16.0 + 8 - ctx.sensors().x());
    }

    private double distance(long cell, TickContext ctx) {
        return Math.hypot(HunterCell.x(cell) * 16.0 + 8 - ctx.sensors().x(), HunterCell.z(cell) * 16.0 + 8 - ctx.sensors().z());
    }

    private NodeResult waiting(TickContext ctx, String reason) {
        route.runState().waiting(reason, ctx.tick());
        return new Running(reason);
    }

    private NodeResult awaitArrivalView(TickContext ctx, HunterGrid grid) {
        ArrivalView view = route.acquisition().arrival() && (ctx.tick() - arrivalWaitStarted < ARRIVAL_VIEW_WAIT_TICKS || !arrivalViewLogged) ? arrivalView(grid) : null;
        if (view != null && !route.acquisition().selectionEnd() && ctx.tick() - arrivalWaitStarted < ARRIVAL_VIEW_WAIT_TICKS && !view.ready()) {
            return waiting(ctx, "waiting for the arrival view to load");
        }
        if (view != null && !arrivalModernLogged) {
            arrivalModernLogged = true;
            route.runtime().log(HunterArrivalModern.line(route, grid));
        }
        if (view != null) arrivalOldChunks = view.old();
        if (view != null) arrivalViewReady = view.ready();
        if (view != null) arrivalTrails = view.trails();
        if (route.session().area() == null && view != null && noTrace(view.ready(), !trailInView(grid, route.branch().acquisitionHeading()).found(), ordered(), route.crossingRun().crossingHold().lookOnly())
            && route.acquisition().crossingArrival() && route.passageZones().openCrossing() != null && arrivalPortalPresent(view)) return returnThroughArrivalPortal(ctx, view);
        if (view != null && !route.crossingRun().crossingHold().lookOnly()) decideSurfaceExit(HunterSurfaceExit.Target.BRANCHES, "arrival-view");
        if (view != null && !arrivalViewLogged) {
            arrivalViewLogged = true;
            route.runtime().log("ARRIVAL_VIEW seen=" + view.seen() + "/" + view.total() + " oldChunks=" + view.old() + "/" + view.total() + " genArrivals=" + view.generated()
                + " waited=" + (ctx.tick() - arrivalWaitStarted) + " ready=" + view.ready());
        }
        return null;
    }

    static boolean noTrace(boolean viewReady, boolean nothingInView, boolean lineToFly, boolean lookOnly) {
        return viewReady && nothingInView && !lineToFly && !lookOnly;
    }

    private boolean arrivalPortalPresent(ArrivalView view) {
        if (HunterArrivalPortalKind.present(route)) return true;
        if (!noReturnPortalLogged) route.runtime().log("ARRIVAL_NO_TRACE_RETURN_UNAVAILABLE reason=no-arrival-portal oldChunks=" + view.old() + " action=surface-exit-as-before");
        noReturnPortalLogged = true;
        return false;
    }

    private NodeResult returnThroughArrivalPortal(TickContext ctx, ArrivalView view) {
        route.runtime().log("ARRIVAL_NO_TRACE reason=" + noTraceReason(view.old()) + " seen=" + view.seen() + "/" + view.total() + " oldChunks=" + view.old()
            + " trails=" + view.trails() + " genArrivals=" + view.generated() + " waited=" + (ctx.tick() - arrivalWaitStarted) + " crossing=" + route.passageZones().openCrossing().id()
            + " action=return-through-the-arrival-portal");
        route.crossingLearning().nothingFoundAfterCrossing();
        route.acquisition().markAcquired();
        route.acquisition().requestNoTraceReturn();
        decideSurfaceExit(HunterSurfaceExit.Target.NONE, "no-trace");
        route.runState().waiting(null, ctx.tick());
        return Success.INSTANCE;
    }

    private String noTraceReason(int oldChunks) {
        if (oldChunks > 0) return "no-trail";
        return route.settings().trailKind().admits(ChunkEra.MODERN_STORED) ? "no-exit-detected-by-the-filter" : "no-old-chunks";
    }

    private NodeResult finishLook(TickContext ctx, HunterGrid grid) {
        boolean found = trailInView(grid, route.branch().acquisitionHeading()).found();
        route.runtime().log("CROSS_LOOK_DONE trails=" + arrivalTrails + " oldChunks=" + arrivalOldChunks + " found=" + found);
        route.crossingRun().crossingHold().lookViewDone(found);
        if (found) return null;
        decideSurfaceExit(HunterSurfaceExit.Target.NONE, "look");
        route.crossingLearning().nothingFoundAfterCrossing();
        route.crossingRun().crossingHold().noteLookReady(route.runState().clockTick());
        route.acquisition().markAcquired();
        route.runtime().log("USER_CROSSING_STAY_ENDED reason=looked");
        route.runState().waiting(null, ctx.tick());
        return Success.INSTANCE;
    }

    private record InView(HunterSegment segment, HunterBand band, Long modern) {
        static final InView NONE = new InView(null, null, null);

        boolean found() { return segment != null || band != null || modern != null; }
    }

    private InView trailInView(HunterGrid grid, double heading) {
        boolean arrival = route.acquisition().arrival();
        HunterSegment segment = route.navigation().nearest(grid, route.session().dimension(), route.navigation().x(), route.navigation().z(), heading,
            route.navigation().tuning(), ChunkEra.OLD_112, arrival);
        if (segment != null) return new InView(segment, null, null);
        if (arrival && arrivalOldChunks == 0) return arrivalModernTrail(grid, heading);
        HunterBand band = arrival ? arrivalBand(grid) : band(grid, heading);
        if (band != null) return new InView(null, band, null);
        Long modern = route.navigation().modernTrail(grid, route.session().dimension(), route.navigation().x(), route.navigation().z(),
            route.player().viewDistance(), route.navigation().tuning(), route.settings().integer("modern-highway-corridor"));
        return modern == null ? InView.NONE : new InView(null, null, modern);
    }

    private InView arrivalModernTrail(HunterGrid grid, double heading) {
        HunterArrivalStored.Cells stored = aboveKnownRemoved(HunterArrivalStored.around(route, grid));
        int margin = route.settings().integer("acquire-band-chunks");
        HunterArrivalDisk.Outcome outcome = HunterArrivalDisk.decide(stored.offsets(), arrivalViewReady, stored.viewRadius(), margin, heading);
        boolean hunterPortal = HunterArrivalPortalKind.of(route) == HunterArrivalPortalKind.SHAPE;
        boolean follow = follows(hunterPortal, outcome);
        boolean undecided = !hunterPortal && outcome.kind() == HunterArrivalDisk.Kind.UNDECIDABLE && arrivalViewReady;
        String text = outcome.text() + " hunterPortal=" + hunterPortal + " viewReady=" + arrivalViewReady + " margin=" + margin + " view=" + stored.viewRadius()
            + " flownWidth=" + HunterArrivalStored.FLOWN_WIDTH_CHUNKS + " flownNear=" + stored.flownNear() + " acted=" + follow;
        if (!text.equals(arrivalDecision)) {
            arrivalDecision = text;
            route.runtime().log("ARRIVAL_MODERN_DECISION " + text);
        }
        if (follow) return new InView(null, null, HunterCell.key(route.navigation().x() + outcome.target()[0], route.navigation().z() + outcome.target()[1]));
        return undecided ? nearestStored(stored) : InView.NONE;
    }

    private HunterArrivalStored.Cells aboveKnownRemoved(HunterArrivalStored.Cells around) {
        List<int[]> kept = around.offsets().stream().filter(offset -> !route.navigation().aboveKnownTrail(
            HunterCell.key(route.navigation().x() + offset[0], route.navigation().z() + offset[1]))).toList();
        int removed = around.offsets().size() - kept.size();
        if (removed != aboveKnownLogged) {
            aboveKnownLogged = removed;
            if (removed > 0) route.runtime().log("ARRIVAL_ABOVE_KNOWN_TRAIL count=" + removed + " where=arrival");
        }
        return new HunterArrivalStored.Cells(kept, around.trails(), around.viewRadius(), around.flownNear(), around.generatedStored());
    }

    static boolean follows(boolean hunterPortal, HunterArrivalDisk.Outcome outcome) {
        return !hunterPortal && outcome.kind() == HunterArrivalDisk.Kind.OUTGOING && outcome.target() != null;
    }

    private InView nearestStored(HunterArrivalStored.Cells stored) {
        int[] nearest = null;
        Set<Long> connected = HunterArrivalDisk.connected(stored.offsets(), route.settings().integer("acquire-band-chunks"));
        for (int[] offset : stored.offsets()) if (HunterArrivalDisk.inside(connected, offset[0], offset[1]) && Math.max(Math.abs(offset[0]), Math.abs(offset[1])) > HunterArrivalDisk.SEED_CHUNKS && (nearest == null || Math.hypot(offset[0], offset[1]) < Math.hypot(nearest[0], nearest[1]))) nearest = offset;
        return nearest == null ? InView.NONE : new InView(null, null, HunterCell.key(route.navigation().x() + nearest[0], route.navigation().z() + nearest[1]));
    }

    private NodeResult acquireVisibleTrail(TickContext ctx, HunterGrid grid) {
        if (route.acquisition().arrival() && ordered()) decideSurfaceExit(HunterSurfaceExit.Target.ORDER, "order");
        double heading = route.branch().acquisitionHeading();
        Long pastTheEnd = route.acquisition().lookPastTheEnd() ? HunterTrailPastTheEnd.find(route, grid, heading) : null;
        if (pastTheEnd != null) {
            route.runtime().log("TRAIL_PAST_THE_END cell=" + HunterCell.x(pastTheEnd) + "," + HunterCell.z(pastTheEnd) + " heading=" + Math.round(Math.toDegrees(heading)));
            followBand(pastTheEnd, heading, ctx);
            return Success.INSTANCE;
        }
        InView view = trailInView(grid, heading);
        HunterSegment segment = view.segment();
        if (segment != null) {
            if (route.acquisition().arrival() && !route.acquisition().viewEntry()) heading = direction(segment.centerline().stream()
                .max(Comparator.comparingDouble(cell -> distance(cell, ctx))).orElseThrow(), ctx);
            route.branchControl().select(segment, heading);
            route.movement().aim(route.branch().lastKnown(), ctx);
            noteTrailAfterCrossing();
            route.acquisition().markAcquired();
            route.runState().waiting(null, ctx.tick());
            return Success.INSTANCE;
        }
        HunterBand band = view.band();
        if (band != null) {
            if (route.acquisition().arrival() && !route.acquisition().viewEntry()) heading = direction(band.center(), ctx);
            decideSurfaceExit(HunterSurfaceExit.Target.BRANCHES, "band");
            followBand(band.center(), heading, ctx);
            return Success.INSTANCE;
        }
        Long modern = view.modern();
        if (modern != null) {
            if (route.acquisition().arrival() && !route.acquisition().viewEntry()) heading = direction(modern, ctx);
            decideSurfaceExit(HunterSurfaceExit.Target.BRANCHES, "modern");
            followBand(modern, heading, ctx);
            return Success.INSTANCE;
        }
        return null;
    }

    private NodeResult flyToNearestBranch(TickContext ctx) {
        if (route.session().area() != null) return null;
        HunterSearchTarget nearest = HunterNearestBranch.find(route, ctx.sensors().feetY());
        if (nearest == null) return null;
        route.runtime().log("NEAREST_BRANCH_AFTER_ARRIVAL node=" + route.acquisition().arrivalNode() + " branch=" + nearest.id());
        route.search().begin(new HunterSearchRequest(route.session().dimension(), ctx.tick(), HunterSearchRequest.Reason.CROSSING_ARRIVAL));
        return new Running("flying to the nearest known branch");
    }

    private NodeResult acquireSavedFrontier(TickContext ctx) {
        HunterCrossing crossing = route.passageZones().openCrossing();
        if (route.session().area() == null && crossing != null && !(route.acquisition().arrival() && ordered())) {
            if (route.acquisition().arrival() && ctx.tick() - arrivalWaitStarted < ARRIVAL_MIN_STAY_TICKS) {
                return waiting(ctx, "staying at the arrival to look for a trail");
            }
            route.crossingLearning().nothingFoundAfterCrossing();
            route.acquisition().markAcquired();
            route.runState().waiting(null, ctx.tick());
            decideSurfaceExit(HunterSurfaceExit.Target.NONE, "saved");
            route.runtime().log("CROSSING_EMPTY crossing=" + crossing.id());
            return Success.INSTANCE;
        }
        boolean ready = route.choice().frontierReady(route.crossingRun().skipSelected());
        route.acquisition().noteFrontierWait(!ready);
        if (route.session().area() != null && (route.pilot().areaExitReachable(route) || (ready ? route.choice().next() == null : route.choice().areaSelectionExpired())))
            return route.pilot().checkArea(route, ctx, ready);
        if (!ready) {
            if (frontierWait.open()) route.runtime().log("FRONTIER_WAIT " + route.choice().waitReason());
            NodeResult nearest = route.acquisition().arrival() && !route.choice().fieldPending() ? flyToNearestBranch(ctx) : null;
            return nearest != null ? nearest : waiting(ctx, "waiting for saved private frontier");
        }
        if (route.choice().next() == null) {
            if (frontierWait.open()) HunterFrontierWait.note(route);
            NodeResult nearest = route.acquisition().arrival() ? flyToNearestBranch(ctx) : null;
            if (nearest != null) return nearest;
            route.acquisition().noteNoTrailAvailable();
            route.choice().retryFrontierRead();
            route.runState().waiting("no private trail in sight (highway excluded)", ctx.tick());
            if (route.acquisition().returnAnchorPending() || route.search().islandKnown(route.session().dimension())) {
                return fail(FailureCode.NO_OPTION, "no private trail band under the player in the look direction and no frontier left to read");
            }
            return new Running("no private trail band under the player in the look direction");
        }
        HunterFrontierChosen.note(route, route.choice().selectNext());
        route.branch().chooseFrontier(route.choice().next());
        route.branch().reopenFrontiers();
        if (route.acquisition().arrival()) route.crossingLearning().nothingFoundAfterCrossing();
        route.acquisition().markAcquired();
        route.navigation().paths().forget();
        HunterPathResult<Long> waypoint = route.movement().travelWaypoint(route.branch().frontier().target(), "FRONTIER_PATH id=" + route.branch().frontier().id());
        if (!(waypoint instanceof HunterPathResult.Pending<Long>)) route.movement().aim(waypoint.require(), ctx);
        route.runState().waiting(null, ctx.tick());
        return Success.INSTANCE;
    }

}
