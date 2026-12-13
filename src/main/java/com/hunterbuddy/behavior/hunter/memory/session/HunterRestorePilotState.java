package com.hunterbuddy.behavior.hunter.memory.session;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingHold;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSurfaceExit;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class HunterRestorePilotState extends Action {
    private final HunterRoute route;
    private CompletableFuture<HunterPilotState> loading;
    private Map<HunterDimension, CompletableFuture<HunterGridBits>> bits;

    public HunterRestorePilotState(HunterRoute route) {
        super("restore-pilot-state");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (route.runtime().world().server().isEmpty()) return new Running("waiting for hunter server binding");
            if (loading == null) loading = startLoading();
            if (!route.session().memoryLoaded() || !loading.isDone()) return new Running("waiting for hunter pilot state and memory");
            if (!bitsRestored()) return new Running("waiting for hunter grid bits");
            if (!route.world().available() || !route.world().loaded(route.world().feet())) return new Running("waiting for the column under the bot to load");
            HunterPilotState state = loaded();
            route.sessionKeeper().restore(state, route.world().feet());
            if (route.session().pilotStatePending()) return Success.INSTANCE;
            route.regear().restore(ctx, state.regearReset());
            if (route.session().area() == null) decideSurfaceExit();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void decideSurfaceExit() {
        HunterCrossingHold hold = route.crossingRun().crossingHold();
        HunterSurfaceExit.decide(route, restoredTarget(hold.lookOnly(), route.lineRun().lineToFly(), route.lineRun().lineDimension(), route.session().dimension(), hold.stayAfterUserCrossing()), "path=restored");
    }

    static HunterSurfaceExit.Target restoredTarget(boolean look, boolean lineToFly, HunterDimension lineDimension, HunterDimension current, boolean stay) {
        return HunterSurfaceExit.chosen(look, lineToFly && lineDimension == current, stay, HunterSurfaceExit.Target.NONE);
    }

    private CompletableFuture<HunterPilotState> startLoading() {
        try { return route.runtime().found().loading(); }
        catch (RuntimeException ex) {
            route.runtime().log("PILOT_STATE_UNREADABLE reason=" + ex.getMessage());
            return CompletableFuture.completedFuture(new HunterPilotState());
        }
    }

    private HunterPilotState loaded() {
        try { return loading.join(); }
        catch (RuntimeException ex) {
            route.runtime().log("PILOT_STATE_UNREADABLE reason=" + ex.getMessage());
            return new HunterPilotState();
        }
    }

    private boolean bitsRestored() {
        if (bits == null) bits = loadBits();
        if (!bits.values().stream().allMatch(CompletableFuture::isDone)) return false;
        bits.forEach((dimension, future) -> route.runtime().regions().grid(dimension).restoreBits(future.join()));
        return true;
    }

    private Map<HunterDimension, CompletableFuture<HunterGridBits>> loadBits() {
        Map<HunterDimension, CompletableFuture<HunterGridBits>> loads = new EnumMap<>(HunterDimension.class);
        for (HunterDimension dimension : HunterDimension.values()) loads.put(dimension, route.runtime().regions().loadBits(dimension));
        return loads;
    }
}
