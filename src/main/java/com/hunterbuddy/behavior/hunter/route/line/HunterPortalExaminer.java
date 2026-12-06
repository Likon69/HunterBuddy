package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterLineZone;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongPredicate;

final class HunterPortalExaminer {
    private static final int RECHECK_TICKS = 20;

    private enum Mode { NEAR, PASSED, RECHECK, NEARBY }

    private final HunterLineRun line;
    private final HunterLineEnd end;
    private final HunterPortalExams exams;
    private final HunterPortalJudge judge;
    private final HunterLineDetour detour;
    private final HunterRouteRuntime runtime;
    private final HunterSettings settings;
    private final HunterPlayerView player;
    private final LongPredicate forbidden;
    private final Map<String, Long> watching = new HashMap<>();

    HunterPortalExaminer(HunterLineRun line, HunterLineEnd end, HunterPortalExams exams, HunterPortalJudge judge, HunterLineDetour detour, HunterRouteRuntime runtime,
                         HunterSettings settings, HunterPlayerView player, LongPredicate forbidden) {
        this.line = line;
        this.end = end;
        this.exams = exams;
        this.judge = judge;
        this.detour = detour;
        this.runtime = runtime;
        this.settings = settings;
        this.player = player;
        this.forbidden = forbidden;
    }

    void observe(HunterGrid grid, long tick) {
        for (HunterLinePortalZones.Observed portal : end.takeObserved()) consider(grid, portal.id(), portal.cell());
        recheck(grid, tick);
    }

    void leaving(List<HunterLineTrack> tracks, int track, int index, boolean arrived, HunterGrid grid) {
        if (track < 0 || track >= tracks.size() || index < 0 || index >= tracks.get(track).vertices().size()) return;
        if (tracks.get(track).kinds().get(index) != HunterRouteKind.VISIT) return;
        long cell = tracks.get(track).vertices().get(index);
        if (grid == null) return;
        boolean near = near(cell);
        for (String id : exams.portalsAt(cell)) {
            HunterPortalExams.Exam exam = exams.exam(id);
            if (exam == null || exam.closed()) continue;
            if (!arrived) {
                exams.record(id, new HunterPortalExams.Exam(HunterPortalVerdict.INCOMPLETE, exam.analysed(), exam.cells(), exam.visit(), false, exam.tries()));
                watching.putIfAbsent(id, 0L);
                runtime.log("LEAD_EXAM id=" + id + " verdict=INCOMPLETE reason=skipped");
                continue;
            }
            if (!near && !insideDisk(exam.visit())) {
                defer(id, "passed-far");
                continue;
            }
            judgeAt(grid, id, exam.visit(), exam.tries(), near ? Mode.NEAR : Mode.PASSED);
        }
    }

    int skippedAsForbidden(List<HunterLineTrack> tracks, int track, int index) {
        if (track >= 0 && track < tracks.size() && index >= 0 && index < tracks.get(track).vertices().size() && tracks.get(track).kinds().get(index) == HunterRouteKind.VISIT) {
            for (String id : exams.portalsAt(tracks.get(track).vertices().get(index))) {
                HunterPortalExams.Exam exam = exams.exam(id);
                if (exam == null || exam.closed()) continue;
                watching.remove(id);
                runtime.log("LEAD_EXAM id=" + id + " verdict=none reason=" + (forbidden.test(exam.visit()) ? "forbidden" : "forbidden-visit"));
            }
        }
        return index + 1;
    }

    void resumed(List<HunterLineTrack> tracks, int track, int vertex) {
        for (String id : exams.openOutside(HunterLineVisits.ahead(tracks, track, vertex))) {
            Long visit = exams.visitNear(exams.exam(id).visit());
            if (visit != null && !forbidden.test(visit)) watching.putIfAbsent(id, 0L);
        }
    }

    void lineEnded() {
        exams.forgetBotVisits();
        for (String id : watching.keySet()) {
            HunterPortalExams.Exam exam = exams.exam(id);
            if (exam != null && exam.verdict() == null) runtime.log("LEAD_EXAM id=" + id + " verdict=none reason=never-in-disk");
        }
        watching.clear();
        detour.lineEnded();
    }

    private void consider(HunterGrid grid, String id, long cell) {
        if (watching.containsKey(id)) return;
        if (forbidden.test(cell)) {
            runtime.log("LEAD_EXAM id=" + id + " verdict=none reason=forbidden");
            return;
        }
        HunterPortalExams.Exam prior = exams.exam(id);
        if (prior != null && !worthAnotherVisit(grid, prior, cell)) return;
        String refusal = place(grid, id, cell, prior);
        if (refusal != null) runtime.log("LEAD_EXAM id=" + id + " verdict=none reason=" + refusal);
    }

    private boolean worthAnotherVisit(HunterGrid grid, HunterPortalExams.Exam prior, long cell) {
        if (exams.botVisit(cell)) return false;
        if (!prior.closed()) return true;
        return prior.verdict() == HunterPortalVerdict.INCOMPLETE && end.zoneAround(grid, cell).analysed() > prior.analysed();
    }

    private String place(HunterGrid grid, String id, long cell, HunterPortalExams.Exam prior) {
        List<HunterLineTrack> tracks = line.plannedTracks();
        LongPredicate zone = point -> HunterLineZone.contains(runtime.world().server(), line.lineDimension(), point);
        Long near = exams.visitNear(cell);
        if (near != null) return attachable(near) ? share(id, cell, near, prior) : judgeNearby(grid, id, cell, prior);
        HunterLineVisits.Placement placement = HunterLineVisits.placement(tracks, line.trackIndex(), Math.max(0, line.lineIndex()), cell, zone);
        if (placement == HunterLineVisits.Placement.OUTSIDE) return "outside-zone";
        if (placement == HunterLineVisits.Placement.BEHIND) return "behind";
        if (exams.botVisitCount() >= settings.integer("lead-max-visits")) return "max-visits";
        line.retrack((current, track, index) -> HunterLineVisits.add(current, track, index, cell, player.viewDistance(), zone));
        if (line.plannedTracks() == tracks) return "refused";
        exams.noteBotVisit(cell, id);
        exams.record(id, new HunterPortalExams.Exam(null, prior == null ? 0 : prior.analysed(), prior == null ? 0 : prior.cells(), cell, false, prior == null ? 1 : prior.tries() + 1));
        runtime.log("LEAD_VISIT_ADDED id=" + id + " cell=" + HunterCell.x(cell) + "," + HunterCell.z(cell) + " tries=" + (prior == null ? 1 : prior.tries() + 1));
        return null;
    }

    private boolean attachable(long visit) { return exams.pending(visit) && !watching.containsKey(exams.portalAt(visit)) && !forbidden.test(visit); }

    private String share(String id, long cell, long visit, HunterPortalExams.Exam prior) {
        String owner = exams.portalAt(visit);
        exams.noteBotVisit(visit, id);
        exams.record(id, new HunterPortalExams.Exam(null, prior == null ? 0 : prior.analysed(), prior == null ? 0 : prior.cells(), cell, false, prior == null ? 1 : prior.tries() + 1));
        runtime.log("LEAD_VISIT_SHARED portal=" + id + " with=" + owner);
        return null;
    }

    private String judgeNearby(HunterGrid grid, String id, long cell, HunterPortalExams.Exam prior) {
        int tries = prior == null ? 1 : prior.tries() + 1;
        if (insideDisk(cell)) {
            judgeAt(grid, id, cell, tries, Mode.NEARBY);
            return null;
        }
        exams.record(id, new HunterPortalExams.Exam(null, prior == null ? 0 : prior.analysed(), prior == null ? 0 : prior.cells(), cell, false, tries));
        defer(id, "nearby-far");
        return null;
    }

    private void defer(String id, String why) {
        watching.putIfAbsent(id, 0L);
        runtime.log("LEAD_WATCH portal=" + id + " why=" + why);
    }

    private void judgeAt(HunterGrid grid, String id, long cell, int tries, Mode mode) {
        boolean announce = mode != Mode.RECHECK;
        boolean real = mode == Mode.NEAR || mode == Mode.RECHECK && exams.exam(id).closed();
        HunterDimension dimension = line.lineDimension();
        HunterPortalJudge.Result result = judge.judge(grid, dimension, cell, end.zoneAround(grid, cell));
        exams.record(id, new HunterPortalExams.Exam(result.verdict(), result.analysed(), result.cells(), cell, real || result.verdict() != HunterPortalVerdict.INCOMPLETE, tries));
        if (announce) runtime.log("LEAD_EXAM id=" + id + " verdict=" + result.verdict() + " analysed=" + result.analysed() + "/" + result.cells() + " reached=" + mode.name().toLowerCase(Locale.ROOT) + " reason=" + result.reason());
        if (result.verdict() == HunterPortalVerdict.INCOMPLETE) watching.putIfAbsent(id, 0L);
        else watching.remove(id);
        if (result.verdict() == HunterPortalVerdict.TRAIL) follow(id, result);
    }

    private void follow(String id, HunterPortalJudge.Result result) {
        if (result.target().kind() == HunterLeadTarget.Kind.BAND) {
            runtime.log("LEAD_EXAM id=" + id + " follow=no reason=target-kind kind=" + result.target().kind());
            return;
        }
        if (!detour.mayFollow(settings.integer("lead-max-follows"))) {
            runtime.log("LEAD_EXAM id=" + id + " follow=no reason=" + (detour.held() || detour.requested() ? "detour-held" : "max-follows") + " kind=" + result.target().kind());
            return;
        }
        detour.request(id, result.target(), line.heading());
        runtime.log("LEAD_EXAM id=" + id + " follow=yes kind=" + result.target().kind());
    }

    private void recheck(HunterGrid grid, long tick) {
        for (Map.Entry<String, Long> watched : new ArrayList<>(watching.entrySet())) {
            HunterPortalExams.Exam exam = exams.exam(watched.getKey());
            if (exam == null) {
                watching.remove(watched.getKey());
                continue;
            }
            if (!insideDisk(exam.visit())) {
                if (exam.verdict() != null) watching.remove(watched.getKey());
                continue;
            }
            if (tick - watched.getValue() < RECHECK_TICKS) continue;
            watching.put(watched.getKey(), tick);
            judgeAt(grid, watched.getKey(), exam.visit(), exam.tries(), Mode.RECHECK);
            HunterPortalExams.Exam now = exams.exam(watched.getKey());
            if (now.verdict() != exam.verdict()) runtime.log("LEAD_EXAM id=" + watched.getKey() + " verdict=" + now.verdict() + " analysed=" + now.analysed() + "/" + now.cells() + " reason=recheck");
        }
    }

    private boolean near(long cell) {
        return Math.hypot(player.x() - (HunterCell.x(cell) * 16.0 + 8), player.z() - (HunterCell.z(cell) * 16.0 + 8)) <= settings.decimal("air-arrival-blocks");
    }

    private boolean insideDisk(long cell) {
        return Math.hypot(HunterCell.x(cell) - (player.x() / 16), HunterCell.z(cell) - (player.z() / 16)) <= HunterLinePortalZones.RADIUS_CHUNKS;
    }
}
