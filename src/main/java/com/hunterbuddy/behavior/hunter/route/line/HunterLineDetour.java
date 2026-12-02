package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.search.HunterSearchState;
import java.util.List;
import java.util.function.Supplier;

public final class HunterLineDetour {
    public enum Phase { ACQUIRING, FOLLOWING, RESTORED }

    record Request(String portal, HunterLeadTarget target, double heading) {}

    private final HunterLineRun line;
    private final HunterSearchSlots search;
    private final HunterRouteRuntime runtime;
    private final HunterRouteSession session;
    private Request request;
    private HunterLineState kept;
    private HunterSearchState preLineSearch;
    private String portal;
    private String leadBranch;
    private boolean over;
    private HunterBranchEnd lastEnd;
    private Phase phase = Phase.ACQUIRING;
    private long phaseTick;
    private long noBranchSince = -1;
    private int follows;

    HunterLineDetour(HunterLineRun line, HunterSearchSlots search, HunterRouteRuntime runtime, HunterRouteSession session) {
        this.line = line;
        this.search = search;
        this.runtime = runtime;
        this.session = session;
    }

    public boolean held() { return kept != null; }

    boolean trailEnded() { return lastEnd != null; }

    public boolean heldSelection() { return kept != null && kept.selection(); }

    public void yieldToOrder() { release("replaced"); }

    public boolean requested() { return request != null && kept == null && line.lineActive(); }

    boolean mayFollow(int maximum) { return kept == null && request == null && follows < maximum; }

    void request(String portal, HunterLeadTarget target, double heading) { request = new Request(portal, target, heading); }

    Request takeRequest() {
        Request taken = request;
        request = null;
        return taken;
    }

    public boolean resumable() { return kept != null && (otherDimension() || over || lastEnd != null); }

    boolean otherDimension() { return kept != null && kept.dimension() != session.dimension(); }

    void lineEnded() {
        follows = 0;
        request = null;
    }

    void markOver(boolean value) { over = value; }

    public void noteBranchEnd(HunterBranchEnd end, Supplier<String> candidate) {
        if (kept == null || !endsLead(end)) return;
        lastEnd = end;
        runtime.log("LEAD_TRAIL_END branch=" + end.branch() + " cap=" + (end.cap() == null ? "none" : HunterCell.x(end.cap()) + "," + HunterCell.z(end.cap()))
            + " portal=" + (end.portal() == null ? "none" : end.portal()) + " endPlace=" + end.place());
        runtime.log(candidate.get());
    }

    String resumeReason() { return lastEnd == null ? "lead-over" : lastEnd.tipReason(); }

    private boolean endsLead(HunterBranchEnd end) {
        if (end.branch() == null) return phase == Phase.FOLLOWING;
        return leadBranch != null && HunterTrailMap.leadsTo(end.branch(), leadBranch, end.continuedFrom());
    }

    public List<HunterLineTrack> keptTracks() { return kept == null ? List.of() : kept.tracks(); }

    Phase phase() { return phase; }

    String leadBranch() { return leadBranch; }

    long phaseTick() { return phaseTick; }

    long noBranchSince() { return noBranchSince; }

    void noteNoBranch(long since) { noBranchSince = since; }

    void follow(String branch, long tick) {
        if (phase != Phase.FOLLOWING) phaseTick = tick;
        leadBranch = branch;
        phase = Phase.FOLLOWING;
        noBranchSince = -1;
    }

    void suspend(Request taken, long tick) {
        preLineSearch = line.lineSnapshot();
        kept = line.detach();
        portal = taken.portal();
        leadBranch = null;
        phase = Phase.ACQUIRING;
        phaseTick = tick;
        noBranchSince = -1;
        follows++;
        search.end("LEAD_DETOUR");
        runtime.log("LEAD_LINE_KEPT vertex=" + kept.vertex() + " portal=" + portal);
    }

    void resume(String reason) {
        if (kept == null) return;
        HunterLineState saved = kept;
        HunterSearchState before = preLineSearch;
        clear();
        runtime.log("LEAD_RESUME reason=" + reason + " vertex=" + saved.vertex());
        try {
            HunterLineResume.announce(runtime, saved.tracks().size(), saved.track(), saved.vertex(), line.returnZones());
            line.resumeKept(saved, before);
        } catch (RuntimeException ex) {
            runtime.log("LEAD_KEPT_LINE_LOST line=" + saved.text() + " why=resume-failed");
            throw ex;
        }
    }

    public void release(String why) {
        if (kept == null) return;
        HunterLineState saved = kept;
        HunterSearchState before = preLineSearch;
        clear();
        runtime.log("LEAD_KEPT_LINE_LOST line=" + saved.text() + " why=" + why);
        line.resumeKept(saved, before);
        line.cancelLine();
    }

    public HunterKeptLineState state() {
        return kept == null ? null : new HunterKeptLineState(kept, preLineSearch, portal, leadBranch, phase.name());
    }

    public void restore(HunterKeptLineState saved, long tick) {
        clear();
        if (saved == null) return;
        String invalid = saved.line() == null ? "invalid saved line" : saved.line().invalid();
        if (invalid != null) {
            runtime.log("LEAD_KEPT_LINE_LOST reason=" + invalid);
            return;
        }
        kept = saved.line();
        preLineSearch = saved.preLineSearch() == null ? HunterSearchState.NONE : saved.preLineSearch();
        portal = saved.portal();
        leadBranch = saved.leadBranch();
        phase = Phase.RESTORED;
        phaseTick = tick;
        runtime.log("LEAD_LINE_KEPT restored=true vertex=" + kept.vertex() + " portal=" + portal + " session=" + session.dimension());
    }

    private void clear() {
        lastEnd = null;
        over = false;
        kept = null;
        preLineSearch = null;
        portal = null;
        leadBranch = null;
        noBranchSince = -1;
        request = null;
    }
}
