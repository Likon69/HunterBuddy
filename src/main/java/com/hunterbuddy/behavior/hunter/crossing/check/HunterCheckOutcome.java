package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class HunterCheckOutcome {
    private final Set<String> flags = new HashSet<>();
    private final Map<Long, ChunkEra> eras = new HashMap<>();
    private final Map<HunterSignal.Kind, Long> signals = new EnumMap<>(HunterSignal.Kind.class);
    private HunterCheckRecord.Result result = HunterCheckRecord.Result.ABORTED;
    private String detail = "check started";
    private boolean fatal;
    private boolean persisted;
    private boolean committed;
    private String failedStage;
    private boolean persistFailed;
    private boolean interruptedSaved;

    void abort(HunterCheckContext check, String reason, HunterCheckRecord.Result failure) {
        failedStage = check.stages().current();
        if (result == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL || result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) flags.add("OBSERVED_" + result);
        result = failure; detail = reason;
        fatal |= check.route().runtime().world().dimension() != check.originDimension() || failure == HunterCheckRecord.Result.FAILED_RETURN;
    }

    void classifyDestination(HunterCheckContext check, HunterPortalShape portal) {
        result = HunterCheckRecord.classify(check.journey().expected(), check.journey().destination(), portal.corners());
        if (result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) flags.add("AMBIGUOUS");
        detail = "destination distance=" + check.journey().expected().chebyshev(check.journey().destination()) + " corners=" + portal.corners();
    }

    void confirmReturn(HunterCheckContext check) {
        result = HunterCheckRecord.classify(check.journey().expected(), check.journey().destination(),
            check.portalState().destinationPortal() == null ? 0 : check.portalState().destinationPortal().corners());
        detail = "returned through crossing " + check.returnCrossing().id();
    }

    void failPersistence(HunterCheckContext check, String failure) {
        fatal = true;
        persistFailed = true;
        check.route().runState().noteResult("portal check could not persist: " + failure);
        detail = check.route().runState().result();
        flags.add("PERSIST_FAILED");
    }

    void refusePersistence() { fatal = true; flags.add("PERSIST_FAILED"); }
    void noteFailedReturn() { result = HunterCheckRecord.Result.FAILED_RETURN; }
    void commit() { committed = true; }
    void markPersisted() { persisted = true; }
    void markInterruptedSaved() { interruptedSaved = true; }
    void noteFailedStage(String stage) { failedStage = stage; }

    public Set<String> flags() { return java.util.Collections.unmodifiableSet(flags); }

    Map<Long,ChunkEra> eras() { return java.util.Collections.unmodifiableMap(eras); }

    Map<HunterSignal.Kind,Long> signals() { return java.util.Collections.unmodifiableMap(signals); }

    public HunterCheckRecord.Result result() { return result; }

    public String detail() { return detail; }

    boolean persisted() { return persisted; }

    boolean committed() { return committed; }

    String failedStage() { return failedStage; }

    boolean persistFailed() { return persistFailed; }

    boolean interruptedSaved() { return interruptedSaved; }

    public ChunkEra noteEra(Long key, ChunkEra era) { return eras.put(key, era); }

    public boolean addFlag(String value) { return flags.add(value); }
    public boolean removeFlag(String value) { return flags.remove(value); }

    public Long noteSignals(HunterSignal.Kind kind, Long count, java.util.function.BiFunction<? super Long, ? super Long, ? extends Long> merge) {
        return signals.merge(kind, count, merge); }
}
