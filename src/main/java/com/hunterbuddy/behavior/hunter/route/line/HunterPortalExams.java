package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class HunterPortalExams {
    public record Exam(HunterPortalVerdict verdict, int analysed, int cells, long visit, boolean closed, int tries) {}

    private final Map<String, Exam> exams = new LinkedHashMap<>();
    private final Map<Long, List<String>> botVisits = new LinkedHashMap<>();

    Exam exam(String portal) { return exams.get(portal); }

    void record(String portal, Exam exam) { exams.put(portal, exam); }

    void noteBotVisit(long cell, String portal) { botVisits.computeIfAbsent(cell, ignored -> new ArrayList<>()).add(portal); }

    public boolean botVisit(long cell) { return botVisits.containsKey(cell); }

    public String describe(long cell) {
        List<String> portals = botVisits.get(cell);
        if (portals == null) return null;
        StringBuilder text = new StringBuilder("automatic visit: hunter portal " + portals.getFirst() + ", verdict " + verdictText(portals.getFirst()));
        if (portals.size() > 1) {
            text.append(" + ").append(portals.size() - 1).append(" other portal(s):");
            for (String other : portals.subList(1, portals.size())) text.append(" ").append(other).append(" ").append(verdictText(other));
        }
        return text.toString();
    }

    private String verdictText(String portal) {
        Exam exam = exams.get(portal);
        return exam == null || exam.verdict() == null ? "pending" : exam.verdict().name().toLowerCase(Locale.ROOT);
    }

    boolean botVisitAt(List<Long> cells, int index) { return index >= 0 && index < cells.size() && botVisit(cells.get(index)); }

    int firstPending(List<Long> cells, int from) {
        for (int index = Math.max(0, from); index < cells.size(); index++) if (pending(cells.get(index))) return index;
        return cells.size();
    }

    boolean pending(long cell) {
        for (String portal : portalsAt(cell)) {
            Exam exam = exams.get(portal);
            if (exam == null || exam.verdict() == null) return true;
        }
        return false;
    }

    Long visitNear(long cell) {
        for (long visit : botVisits.keySet()) {
            if (Math.abs(HunterCell.x(visit) - HunterCell.x(cell)) <= 1 && Math.abs(HunterCell.z(visit) - HunterCell.z(cell)) <= 1) return visit;
        }
        return null;
    }

    public String describeProjected(long cell, double factor) {
        for (long visit : botVisits.keySet()) if (HunterLineVisits.original(visit, factor) == cell) return describe(visit);
        return null;
    }

    String portalAt(long cell) { List<String> portals = botVisits.get(cell); return portals == null ? null : portals.getFirst(); }

    List<String> portalsAt(long cell) { List<String> portals = botVisits.get(cell); return portals == null ? List.of() : List.copyOf(portals); }

    int botVisitCount() { return botVisits.size(); }

    void forgetBotVisits() { botVisits.clear(); }

    List<String> openOutside(Set<Long> ahead) {
        List<String> open = new ArrayList<>();
        exams.forEach((portal, exam) -> {
            Long visit = botVisits.containsKey(exam.visit()) ? Long.valueOf(exam.visit()) : visitNear(exam.visit());
            boolean waiting = !exam.closed() && (exam.verdict() == null || exam.verdict() == HunterPortalVerdict.INCOMPLETE);
            if (waiting && visit != null && !ahead.contains(visit)) open.add(portal);
        });
        return open;
    }

    public HunterPortalExamsState state() {
        List<HunterPortalExamsState.Exam> saved = new ArrayList<>();
        exams.forEach((portal, exam) -> saved.add(new HunterPortalExamsState.Exam(portal, exam.verdict() == null ? "" : exam.verdict().name(),
            exam.analysed(), exam.cells(), exam.visit(), exam.closed(), exam.tries())));
        List<HunterPortalExamsState.Visit> visits = new ArrayList<>();
        botVisits.forEach((cell, portals) -> portals.forEach(portal -> visits.add(new HunterPortalExamsState.Visit(cell, portal))));
        return new HunterPortalExamsState(saved, visits);
    }

    public void restore(HunterPortalExamsState saved) {
        exams.clear();
        botVisits.clear();
        if (saved == null) return;
        for (HunterPortalExamsState.Exam exam : saved.exams()) exams.put(exam.portal(), new Exam(verdict(exam.verdict()), exam.analysed(), exam.cells(),
            exam.visit(), exam.reached(), exam.tries()));
        for (HunterPortalExamsState.Visit visit : saved.visits()) noteBotVisit(visit.cell(), visit.portal());
    }

    private static HunterPortalVerdict verdict(String name) {
        for (HunterPortalVerdict verdict : HunterPortalVerdict.values()) if (verdict.name().equals(name)) return verdict;
        return null;
    }
}
