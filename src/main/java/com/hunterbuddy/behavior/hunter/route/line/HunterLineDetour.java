package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndPlace;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchState;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.search.HunterSearchState;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class HunterLineDetour {
    public enum Phase { ACQUIRING, FOLLOWING, RESTORED }

    public static final String CROSSING_RETURNED = "crossing-returned";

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
    private final HunterTrailEndRestore endRestore = new HunterTrailEndRestore();
    private Phase phase = Phase.ACQUIRING;
    private long phaseTick;
    private long noBranchSince = -1;
    private int follows;
    public static final int MAX_DEPTH = 2;

    private String crossingId;
    private final List<HunterDetourLevel> outer = new ArrayList<>();
    private boolean crossed;
    private HunterDetourPassages passages = HunterDetourPassages.NONE;
    private HunterNode offered;
    private String offeredLine;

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

    public boolean resumable(Predicate<String> crossingFinished) {
        if (passageAtHome()) return false;
        if (!outer.isEmpty()) return false;
        return kept != null && (crossingId == null ? otherDimension() || over || lastEnd != null : crossingFinished.test(crossingId));
    }

    public String crossingId() { return crossingId; }

    public boolean lineToResume(Predicate<String> crossingFinished) {
        return !crossed && (passages.lost() || crossingId != null) && resumable(crossingFinished);
    }

    public HunterBranchEnd trailEnd() { return lastEnd; }

    public String originPortal() { return portal; }

    public HunterDetourPassages passages() { return passages; }

    public boolean passageAtHome() { return kept != null && passages.active() && !otherDimension(); }

    public int depth() { return outer.size() + (crossingId == null ? 0 : 1); }

    public boolean crossed() { return crossed; }

    public boolean passageSearchOpen() { return kept != null && crossingId == null && lastEnd == null && phase == Phase.FOLLOWING && !passages.active(); }

    public HunterNode offeredPassage() { return offered; }

    public void offerPassage(HunterNode node, String line) {
        offered = node;
        if (line != null && !line.equals(offeredLine)) runtime.log(line);
        offeredLine = line;
    }

    public void attempt(String node) { if (kept != null) passages = passages.attempted(node); }

    public void beginPassage(HunterNode node, HunterBranchState trail) {
        if (kept == null) return;
        passages = passages.begun(node.id(), trail);
        offered = null;
        runtime.log("LEAD_PASSAGE_BEGIN node=" + node.id() + " segment=" + trail.segment().id() + " tried=" + passages.tried().size());
    }

    public void trailResumed(long tick) {
        if (!passages.active()) return;
        runtime.log("LEAD_PASSAGE_END reason=refollowed node=" + passages.current() + " tried=" + passages.tried().size());
        crossingId = null;
        crossed = false;
        over = false;
        lastEnd = null;
        leadBranch = null;
        phase = Phase.ACQUIRING;
        phaseTick = tick;
        noBranchSince = -1;
        passages = passages.ended();
    }

    public void trailLost(String reason) {
        if (!passages.active()) return;
        runtime.log("LEAD_PASSAGE_END reason=" + reason + " node=" + passages.current() + " tried=" + passages.tried().size());
        crossingId = null;
        crossed = false;
        over = true;
        lastEnd = null;
        leadBranch = null;
        noBranchSince = -1;
        passages = passages.trailLost();
    }

    public HunterDimension lineDimension() { return kept == null ? null : kept.dimension(); }

    public boolean isOver() { return over; }

    public void beginCrossing(String id) {
        if (kept == null) return;
        if (crossingId != null && crossed && outer.isEmpty()) {
            outer.add(new HunterDetourLevel(crossingId, crossed, leadBranch, phase.name(), passages, session.dimension()));
            crossed = false;
            over = false;
            lastEnd = null;
            leadBranch = null;
            passages = passages.ended();
            runtime.log("LEAD_LEVEL_PUSH depth=" + (outer.size() + 1) + " crossing=" + id + " tried=" + passages.tried().size() + " follows=" + follows);
        }
        crossingId = id;
    }

    public boolean popLevel(long tick) {
        if (kept == null || outer.isEmpty()) return true;
        HunterDetourLevel level = outer.getLast();
        if (level.dimension() != null && level.dimension() != session.dimension()) return false;
        outer.removeLast();
        List<String> tried = new ArrayList<>(level.passages().tried());
        for (String node : passages.tried()) if (!tried.contains(node)) tried.add(node);
        String finished = crossingId;
        boolean returned = crossed;
        crossingId = level.crossingId();
        crossed = level.crossed();
        leadBranch = level.leadBranch();
        phase = Phase.valueOf(level.phase());
        passages = new HunterDetourPassages(level.passages().current(), tried, level.passages().trail(), level.passages().lost());
        over = false;
        lastEnd = null;
        offered = null;
        offeredLine = null;
        noBranchSince = -1;
        phaseTick = tick;
        runtime.log("LEAD_LEVEL_POP depth=" + depth() + " finished=" + finished + " returned=" + returned + " tried=" + tried.size() + " follows=" + follows);
        return true;
    }

    public boolean levelFinished(Predicate<String> crossingFinished) {
        return kept != null && !outer.isEmpty() && crossingId != null && crossingFinished.test(crossingId);
    }

    public boolean stackBroken(Predicate<String> known) {
        return kept != null && outer.stream().anyMatch(level -> !known.test(level.crossingId()));
    }

    public void arrived(String id, long tick) {
        if (kept == null || crossingId == null || !crossingId.equals(id)) return;
        crossed = true;
        over = false;
        lastEnd = null;
        leadBranch = null;
        phase = Phase.ACQUIRING;
        phaseTick = tick;
        noBranchSince = -1;
        runtime.log("LEAD_CROSSING_ARRIVED crossing=" + id);
    }

    public boolean otherDimension() { return kept != null && (kept.dimension() != session.dimension() || !outer.isEmpty()); }

    void lineEnded() {
        follows = 0;
        request = null;
    }

    void markOver(boolean value) { over = over || value; }

    public void noteBranchEnd(HunterBranchEnd end, Supplier<String> candidate) {
        if (kept == null || !endsLead(end)) return;
        if (end.place() == HunterEndPlace.AREA_LIMIT) {
            markOver(true);
            return;
        }
        lastEnd = end;
        runtime.log("LEAD_TRAIL_END " + endText(end));
        runtime.log(candidate.get());
    }

    private static String endText(HunterBranchEnd end) {
        return "branch=" + end.branch() + " cap=" + (end.cap() == null ? "none" : HunterCell.x(end.cap()) + "," + HunterCell.z(end.cap()))
            + " portal=" + (end.portal() == null ? "none" : end.portal()) + " endPlace=" + end.place();
    }

    HunterTrailEndRestore endRestore() { return endRestore; }

    boolean endPending() { return endRestore.pending(); }

    void restoredEndReady(HunterBranchEnd end, String candidate) {
        endRestore.clear();
        lastEnd = end;
        runtime.log("LEAD_TRAIL_END_RESTORED " + endText(end));
        runtime.log(candidate);
    }

    void restoredEndDropped(String reason) {
        HunterTrailEndRestore.Saved saved = endRestore.saved();
        endRestore.clear();
        over = true;
        runtime.log("LEAD_TRAIL_END_RESTORED dropped reason=" + reason + " portal=" + (saved == null || saved.portal() == null ? "none" : saved.portal()));
    }

    private HunterTrailEndRestore.Saved savedEnd() {
        if (crossingId != null) return null;
        return lastEnd != null ? HunterTrailEndRestore.Saved.of(lastEnd) : endRestore.saved();
    }

    public String resumeReason() {
        if (crossingId == null) return lastEnd == null ? "lead-over" : lastEnd.tipReason();
        return crossed ? CROSSING_RETURNED : phase == Phase.RESTORED ? "restored" : "crossing-failed-outbound";
    }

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

    void holdClock(long tick) {
        if (phase != Phase.FOLLOWING) phaseTick = tick;
        noBranchSince = -1;
    }

    public int follows() { return follows; }

    boolean switchTo(String branch, long tick, int maximum) {
        if (kept == null || follows >= maximum) return false;
        follows++;
        leadBranch = branch;
        phase = Phase.FOLLOWING;
        phaseTick = tick;
        noBranchSince = -1;
        runtime.log("LEAD_SWITCH branch=" + branch + " follows=" + follows + "/" + maximum);
        return true;
    }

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

    private record Lost(HunterLineState saved, HunterSearchState before, boolean elsewhere) {}

    public void release(String why) {
        Lost lost = detach(why);
        if (lost == null) return;
        if (lost.elsewhere()) line.keptLineLostElsewhere(why);
        else reinstall(lost);
    }

    public void lose(String why) {
        Lost lost = detach(why);
        if (lost == null) return;
        if (!lost.elsewhere()) {
            reinstall(lost);
            return;
        }
        line.keptLineLostElsewhere(why);
        line.closeLostOrder(why, lost.saved().selection());
    }

    private Lost detach(String why) {
        if (kept == null) return null;
        Lost lost = new Lost(kept, preLineSearch, otherDimension());
        clear();
        runtime.log("LEAD_KEPT_LINE_LOST line=" + lost.saved().text() + " why=" + why);
        if (lost.elsewhere()) search.restore(new HunterSearchState(null, null, lost.before() == null ? java.util.Map.of() : lost.before().islands()));
        return lost;
    }

    private void reinstall(Lost lost) {
        line.resumeKept(lost.saved(), lost.before());
        line.cancelLine();
    }

    public HunterKeptLineState state() {
        return kept == null ? null : new HunterKeptLineState(kept, preLineSearch, portal, leadBranch, phase.name(), crossingId, passages, savedEnd(), follows, List.copyOf(outer), crossed);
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
        crossingId = saved.crossingId();
        outer.addAll(saved.outer() == null ? List.of() : saved.outer());
        crossed = !outer.isEmpty() && saved.crossed() != null ? saved.crossed() : crossingId != null && otherDimension();
        passages = saved.passages() == null ? HunterDetourPassages.NONE : saved.passages();
        follows = saved.follows();
        if (!passages.valid()) {
            runtime.log("LEAD_PASSAGE_END reason=invalid-trail node=" + passages.current());
            passages = passages.ended();
        }
        over = passages.lost();
        if (crossingId == null && saved.trailEnd() != null) endRestore.hold(saved.trailEnd());
        phase = Phase.RESTORED;
        phaseTick = tick;
        if (passages.active() || !passages.tried().isEmpty()) runtime.log("LEAD_PASSAGE_RESTORED active=" + passages.active() + " tried=" + passages.tried().size());
        runtime.log("LEAD_LINE_KEPT restored=true vertex=" + kept.vertex() + " portal=" + portal + " session=" + session.dimension());
    }

    private void clear() {
        endRestore.clear();
        passages = HunterDetourPassages.NONE;
        offered = null;
        offeredLine = null;
        crossingId = null;
        outer.clear();
        crossed = false;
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
