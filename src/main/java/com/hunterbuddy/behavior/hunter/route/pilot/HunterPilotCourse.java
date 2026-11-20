package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCourseSearch;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.util.math.BlockPos;

public final class HunterPilotCourse {

    public static final int CELL_BLOCKS = 16;

    private static final int LOOKAHEAD_CELLS = 256;

    private static final int PROJECTION_WINDOW_CELLS = 4;

    private static final int MATCHED_AHEAD_CELLS = 6;

    private static final double CURSOR_EPSILON = .001;

    private final HunterCourseSearch search = new HunterCourseSearch();

    private final List<String> searchRefusals = new ArrayList<>();

    private final Map<Long, HunterCellKnowledge> knowledge = new HashMap<>();

    private String branch;

    private String memory;

    private List<Long> line = List.of();

    private double playerCursor;

    private long extendedAt = -PASS_TICKS;

    private final HunterCourse course;

    public static final int PASS_TICKS = 4;

    public static String describe(Long cell) {
        return cell == null ? "none" : HunterCell.x(cell) + "," + HunterCell.z(cell);
    }

    public boolean representsSameTrail(String engaged) {
        HunterTrailMap.Branch replacement = position.grid().trailMap().branch(engaged);
        if (replacement == null || course.empty() || !course.belongsTo(branch)) return false;
        List<Long> course = this.course.line();
        int held = this.course.index();
        return Stream.of(held, Math.min(course.size() - 1, held + MATCHED_AHEAD_CELLS)).allMatch(at ->
            HunterPolyline.project(replacement.line(), HunterPolyline.point(course.get(at))).distance() <= replacement.width() / 2 + 1);
    }

    private boolean tipInsideMargin(HunterCourse course) {
        return HunterPolyline.point(course.end()).distanceTo(position.point()) * CELL_BLOCKS <= position.landingMargin();
    }

    private boolean reviseDeadEnd(HunterCourse course, Set<Long> selectedLine) {
        int index = course.index();
        int limit = (int) Math.ceil(extensionRules(selectedLine).reach());
        List<Long> removed = new ArrayList<>();
        for (int cut = 1; cut <= limit && course.line().size() > 2; cut++) {
            removed.addAll(0, course.cutBack(1));
            HunterCourseSearch.Found found = search.extend(course, extensionRules(selectedLine));
            if (found.chain().isEmpty() || removed.contains(found.chain().getFirst())) continue;
            course.extend(found.chain(), found.open());
            noteAppend(found);
            return true;
        }
        course.restore(removed, index);
        return false;
    }

    public void extendCourse() {
        HunterCourse course = this.course;
        if (!seedCourse(course)) return;
        course.advance(position.point(), position.grid().trailMap().width() / 2);
        if (route.runState().clockTick() - extendedAt >= PASS_TICKS) {
            extendedAt = route.runState().clockTick();
            extendAhead(course);
        }
        course.advance(position.point(), position.grid().trailMap().width() / 2);
    }

    private void extendAhead(HunterCourse course) {
        Set<Long> selectedLine = selectedFlightLine();
        int walked = 0;
        for (int segment = 0; segment < position.radius() * 2; segment++) {
            walked++;
            HunterCourseSearch.Found found = search.extend(course, extensionRules(selectedLine));
            searchRefusals.add(found.refusals() + " appended=" + found.chain().size() + " open=" + found.open());
            course.extend(found.chain(), found.open());
            if (found.chain().isEmpty()) {
                if (segment == 0 && found.deadEnd() && tipInsideMargin(course) && reviseDeadEnd(course, selectedLine)) continue;
                break;
            }
            noteAppend(found);
        }
        route.runState().noteTiming(HunterMeasurements::walks, walked);
    }

    private void noteAppend(HunterCourseSearch.Found found) {
        route.runtime().log("COURSE_APPEND tick=" + route.runState().clockTick() + " size=" + course.line().size() + " " + found.choice());
    }

    private boolean seedCourse(HunterCourse course) {
        if (!course.empty() && course.belongsTo(branch)) return true;
        Long seed = branchSeed();
        if (seed == null) return continuesLostBranch(course);
        course.seed(branch, seed);
        return true;
    }

    private Long branchSeed() {
        HunterTrailMap.Branch selected = position.grid().trailMap().branch(branch);
        return selected == null ? null : selected.line().stream().filter(cell -> cell(cell).trail())
            .min(Comparator.comparingDouble(cell -> HunterPolyline.point(cell).distanceTo(position.point()))).orElse(null);
    }

    private boolean continuesLostBranch(HunterCourse course) {
        return !course.empty() && position.grid().trailMap().branch(course.branchId()) == null;
    }

    private Set<Long> selectedFlightLine() {
        HunterMapView view = route.branch().modernTrail() == null ? null : route.branch().modernTrail().view();
        return view == null ? Set.of() : new HashSet<>(view.flightLine(LOOKAHEAD_CELLS));
    }

    private HunterCourseSearch.Rules extensionRules(Set<Long> selectedLine) {
        HunterTrailExclusions exclusions = route.navigation().trailExclusions();
        HunterCourseSearch.Cells cells = courseCells(selectedLine, exclusions);
        HunterCourseSearch.Progress progress = new HunterCourseSearch.Progress(cell -> !behind(cell), this::initialStep, this::senseGain);
        return new HunterCourseSearch.Rules(cells, progress, cellOf(position.point()),
            Math.max(1, (int) Math.ceil(position.grid().trailMap().width() / 2)), position.grid().trailMap().width() / 2 + 1);
    }

    private boolean initialStep(long cell) {
        if (course.line().size() != 1) return true;
        double gain = senseGain(cell);
        return Double.isNaN(gain) || gain > CURSOR_EPSILON;
    }

    private double senseGain(long cell) {
        return course.index() == 0 ? branchGain(cell) : travelGain(cell);
    }

    private double travelGain(long cell) {
        double heading = position.grid().trailMap().travelHeading();
        if (!Double.isFinite(heading)) return Double.NaN;
        HunterGroundPoint tip = HunterPolyline.point(course.end());
        HunterGroundPoint to = HunterPolyline.point(cell);
        return (to.x() - tip.x()) * Math.cos(heading) + (to.z() - tip.z()) * Math.sin(heading);
    }

    private double branchGain(long cell) {
        List<Long> selected = position.grid().trailMap().courseLine();
        if (selected.size() < 2) return Double.NaN;
        HunterGroundPoint seed = HunterPolyline.point(course.line().getFirst());
        int at = Math.min((int) HunterPolyline.project(selected, seed).cursor(), selected.size() - 2);
        HunterGroundPoint from = HunterPolyline.point(selected.get(at));
        HunterGroundPoint next = HunterPolyline.point(selected.get(at + 1));
        HunterGroundPoint to = HunterPolyline.point(cell);
        return (to.x() - seed.x()) * (next.x() - from.x()) + (to.z() - seed.z()) * (next.z() - from.z());
    }

    private HunterCourseSearch.Cells courseCells(Set<Long> selectedLine, HunterTrailExclusions exclusions) {
        return new HunterCourseSearch.Cells(this::cell,
            cell -> !exclusions.forbidden(cell) && (course.contains(cell) || position.grid().trailMap().owner(cell) == null
                || Objects.equals(position.grid().trailMap().owner(cell), branch) || selectedLine.contains(cell)),
            this::flown, exclusions::allowedStep);
    }

    private boolean behind(long cell) {
        List<Long> course = this.course.line();
        if (course.size() < 2) return false;
        int first = this.course.index();
        int last = Math.min(course.size(), first + PROJECTION_WINDOW_CELLS + 1);
        double cursor = first + HunterPolyline.project(course.subList(first, last), position.point()).cursor();
        List<Long> passed = course.subList(0, Math.min(course.size(), (int) Math.ceil(cursor) + 1));
        HunterPolyline.Projection there = HunterPolyline.project(passed, HunterPolyline.point(cell));
        return there.cursor() < cursor - CURSOR_EPSILON && there.distance() <= position.grid().trailMap().width() / 2 + 1
            && position.grid().trailMap().followed(cell, position.grid().trailMap().width() + 2);
    }

    private boolean flown(long cell) { return position.grid().trailMap().followed(cell, position.grid().trailMap().width()); }

    private HunterCellKnowledge cell(long cell) {
        return knowledge.computeIfAbsent(cell, key -> route.navigation().knowledge(position.grid(), route.session().dimension(), key));
    }

    public static long cellOf(HunterGroundPoint point) { return HunterCell.key((int) Math.floor(point.x()), (int) Math.floor(point.z())); }

    public static long cellOf(BlockPos point) { return HunterCell.key(point.getX() >> 4, point.getZ() >> 4); }

    public static HunterGroundPoint center(long cell) {
        HunterGroundPoint point = HunterPolyline.point(cell);
        return new HunterGroundPoint(point.x() * CELL_BLOCKS, point.z() * CELL_BLOCKS);
    }

    private final HunterRoute route;
    private final HunterPilotPosition position;

    HunterPilotCourse(HunterRoute route, HunterPilotPosition position, HunterCourse course) {
        this.route = route;
        this.position = position;
        this.course = course;
    }

    void beginObservation() {
        knowledge.clear();
    }

    void beginEvaluation() {
        searchRefusals.clear();
    }

    public HunterCourse course() {
        return course;
    }

    String branchId() {
        return branch;
    }

    String memoryKey() {
        return memory;
    }

    double cursor() {
        return playerCursor;
    }

    List<String> searchRefusals() {
        return Collections.unmodifiableList(searchRefusals);
    }
    private boolean mapLost;

    void enterSelectedBranch(String id, HunterPilotGoals goalsRun, HunterPilotExits exitsRun) {
        position.refreshGrid();
        resetBranch(id, goalsRun, exitsRun);
        exitsRun.known().clear();
    }

    void evaluateCourse(Sensors sensors, HunterPilotCandidates candidates, HunterPilotProgress progress, HunterPilotGoals goalsRun) {
        prepareFlightFacts(sensors);
        long extending = System.nanoTime();
        extendCourse();
        route.runState().noteTiming(HunterMeasurements::extend, System.nanoTime() - extending);
        if (!projectCourse(goalsRun)) return;
        long selecting = System.nanoTime();
        candidates.updateCandidates();
        route.runState().noteTiming(HunterMeasurements::candidates, System.nanoTime() - selecting);
        progress.trackStall();
        progress.trackWait();
    }

    boolean prepareBranch(HunterPilotGoals goalsRun, HunterPilotExits exitsRun) {
        position.refreshGrid();
        if (position.grid() == null) {
            goalsRun.awaitPerception();
            return false;
        }
        if (!route.branch().following()) return false;
        return engageBranch(position.grid().trailMap().engaged(), goalsRun, exitsRun);
    }

    private boolean engageBranch(String engaged, HunterPilotGoals goalsRun, HunterPilotExits exitsRun) {
        if (engaged == null) return keepBranch(goalsRun);
        mapLost = false;
        if (!sameDimension()) resetBranch(engaged, goalsRun, exitsRun);
        else if (!Objects.equals(branchId(), engaged)) {
            if (representsSameTrail(engaged)) adoptBranch(engaged, exitsRun);
            else resetBranch(engaged, goalsRun, exitsRun);
        }
        return !goalsRun.endMode() || route.trailObservation().nativeEndConfirmed();
    }

    private boolean keepBranch(HunterPilotGoals goalsRun) {
        if (!sameDimension()) {
            goalsRun.awaitPerception();
            return false;
        }
        if (!mapLost) route.runtime().log("MAP_ENGAGED_LOST tick=" + route.runState().clockTick() + " keep=" + branchId());
        mapLost = true;
        return !goalsRun.endMode() || route.trailObservation().nativeEndConfirmed();
    }

    private boolean sameDimension() { return memoryKey() != null && memoryKey().startsWith(route.session().dimension() + ":"); }

    private void adoptBranch(String engaged, HunterPilotExits exitsRun) {
        exitsRun.clearNewExits();
        branch = engaged;
        course.rebind(engaged);
    }

    private void resetBranch(String engaged, HunterPilotGoals goalsRun, HunterPilotExits exitsRun) {
        if (!sameDimension()) exitsRun.abortPeek("dimension-changed");
        exitsRun.clearNewExits();
        goalsRun.resetChoice();
        branch = engaged;
        memory = route.session().dimension() + ":" + branch;
        goalsRun.beginBranch();
    }

    void prepareFlightFacts(Sensors sensors) {
        beginObservation();
        position.observe(sensors);
    }

    private boolean projectCourse(HunterPilotGoals goalsRun) {
        if (course().empty()) {
            goalsRun.markCourseMissing();
            return false;
        }
        line = course.line();
        int first = course.index();
        playerCursor = first + HunterPolyline.project(line.subList(first, Math.min(line.size(), first + 5)), position.point()).cursor();
        return true;
    }}
