package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

final class HunterFollowCarrot {
    private static final int CELL_BLOCKS = 16;
    private static final int CELL_CENTER = 8;
    private static final double BLOCK_CENTER = .5;
    private static final int KNOWN_LOOKAHEAD_CHUNKS = 256;
    private static final int MAX_CARROT_BLOCKS = 400;
    private static final int PROBE_FALLBACK_BLOCKS = 96;
    private static final int CHORD_SAMPLE_BLOCKS = 4;
    private static final long REPORT_TICKS = 40;
    private final HunterRoute route;
    private final HunterCourseSearch search = new HunterCourseSearch();
    private HunterBranchProgress progress;
    private HunterGroundPoint lastTarget;
    private List<HunterGroundPoint> confirmable;
    private HunterGroundPoint confirmed;
    private String confirmedBranch;
    private String lastSearch = "skipped";
    private String reportedDecision;
    private long reportedCell;
    private long reportedAt;
    private BlockPos baritoneGoal;
    private long baritoneGoalAt;

    HunterFollowCarrot(HunterRoute route) { this.route = route; }

    HunterFollowGoal path(Sensors sensors) {
        HunterModernTrail follower = route.modernTrail;
        HunterMapView view = follower == null ? null : follower.view();
        HunterGrid grid = route.runtime.regions().grid();
        progress = view == null || grid == null ? null : grid.trailMap.progression();
        lastSearch = "skipped";
        HunterFollowGoal followed = progress == null ? null : followed(sensors, view, grid);
        return followed != null ? followed : probe(sensors, follower);
    }

    private HunterFollowGoal probe(Sensors sensors, HunterModernTrail follower) {
        BlockPos target = follower == null ? legacyTarget(sensors) : follower.advanceUnseen(sensors, route.lastKnown);
        if (target == null) return null;
        return decided("PROBE", HunterGoalSource.END_SURVEY, List.of(new HunterGroundPoint(sensors.x(), sensors.z()),
            new HunterGroundPoint(target.getX() + BLOCK_CENTER, target.getZ() + BLOCK_CENTER)));
    }

    private BlockPos legacyTarget(Sensors sensors) {
        if (route.target != null) return route.target;
        return BlockPos.ofFloored(sensors.x() + Math.cos(route.heading) * PROBE_FALLBACK_BLOCKS, sensors.feetY(),
            sensors.z() + Math.sin(route.heading) * PROBE_FALLBACK_BLOCKS);
    }

    private HunterFollowGoal followed(Sensors sensors, HunterMapView view, HunterGrid grid) {
        confirm(grid);
        HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
        double risk = HunterTrailCourse.landingRisk(sensors, route.settings);
        follow(view, grid, from);
        int goal = route.course.goal(chunks(from), risk / CELL_BLOCKS, cell -> ahead(from, center(cell), risk));
        route.course.judge();
        if (goal != HunterCourse.NONE) return decided("ROUTE", HunterGoalSource.AHEAD, aimed(courseRoute(from, goal)));
        List<HunterGroundPoint> held = route.course.continuing() ? held(from, risk, grid) : null;
        if (held != null) return decided("HOLD", HunterGoalSource.AHEAD, held);
        if (route.modernTrail.probesConfirmed(route)) return ended(from, view, grid);
        HunterGroundPoint mapTarget = view.target() == null ? null : center(view.target());
        if (mapTarget != null && ahead(from, mapTarget, risk)) return decided("MAP", HunterGoalSource.BRANCH, List.of(from, mapTarget));
        return null;
    }

    private void confirm(HunterGrid grid) {
        String engaged = grid.trailMap.engaged();
        if (!Objects.equals(engaged, confirmedBranch)) {
            confirmed = null;
            confirmedBranch = engaged;
        }
        List<HunterGroundPoint> origin = confirmable;
        confirmable = null;
        if (!track() || baritoneGoal == null || origin == null) return;
        HunterGroundPoint sent = new HunterGroundPoint(baritoneGoal.getX() + BLOCK_CENTER, baritoneGoal.getZ() + BLOCK_CENTER);
        if (HunterCarrotPath.distance(origin, sent) <= CELL_BLOCKS) confirmed = sent;
    }

    private boolean track() {
        BlockPos sent = route.baritone.elytraDestination();
        if (sent == null ? baritoneGoal == null : sent.equals(baritoneGoal)) return false;
        baritoneGoal = sent;
        baritoneGoalAt = route.clockTick;
        return true;
    }

    private boolean ahead(HunterGroundPoint from, HunterGroundPoint point, double risk) {
        double value = progress.of(point);
        return from.distanceTo(point) > risk && value > progress.player() + risk && value >= reached();
    }

    private double reached() {
        if (confirmed == null) return Double.NEGATIVE_INFINITY;
        double value = progress.of(confirmed);
        return Double.isNaN(value) ? Double.NEGATIVE_INFINITY : value;
    }

    private void follow(HunterMapView view, HunterGrid grid, HunterGroundPoint from) {
        HunterCourse course = route.course;
        HunterGroundPoint here = chunks(from);
        String engaged = grid.trailMap.engaged();
        if (!course.empty() && course.belongsTo(engaged)) course.advance(here);
        if (course.empty() || !course.belongsTo(engaged) || !course.near(here, HunterCourseSearch.VIEW_CHUNKS) || course.passed(cellOf(here), here)) {
            course.seed(engaged, cellOf(here));
            lastTarget = null;
        }
        HunterCourseSearch.Found found = search.extend(course, rules(view, grid, here));
        course.extend(found.chain(), found.open());
        lastSearch = "course=" + course.size() + " index=" + course.index() + " added=" + found.chain().size() + " open=" + found.open() + " " + found.refusals();
    }

    private HunterCourseSearch.Rules rules(HunterMapView view, HunterGrid grid, HunterGroundPoint here) {
        HunterTrailExclusions exclusions = route.trailExclusions();
        Set<Long> onLine = new HashSet<>(view.flightLine(KNOWN_LOOKAHEAD_CHUNKS));
        String engaged = grid.trailMap.engaged();
        int maxGap = Math.max(1, (int) Math.ceil(grid.trailMap.width() / 2));
        HunterCourseSearch.Cells cells = new HunterCourseSearch.Cells(cell -> route.navigation.knowledge(grid, route.dimension(), cell),
            cell -> !exclusions.forbidden(cell) && (ownedOrFree(grid.trailMap.owner(cell), engaged) || onLine.contains(cell)),
            cell -> grid.trailMap.followed(cell, grid.trailMap.width()), exclusions::allowedStep);
        HunterCourseSearch.Progress advance = new HunterCourseSearch.Progress(cell -> progress.of(center(cell)), floor(),
            (from, to) -> progress.along(center(from), center(to)));
        return new HunterCourseSearch.Rules(cells, advance, cellOf(here), maxGap, reach(grid));
    }

    private double floor() {
        double end = progress.of(center(route.course.end()));
        return Double.isNaN(end) ? progress.player() : Math.max(progress.player(), end);
    }

    private HunterFollowGoal ended(HunterGroundPoint from, HunterMapView view, HunterGrid grid) {
        lastTarget = null;
        route.course.clear();
        List<Long> back = grid.trailMap.behind(KNOWN_LOOKAHEAD_CHUNKS);
        if (back.size() > 1) return decided("BACKTRACK", HunterGoalSource.BACKTRACK, along(back.subList(1, back.size()), from));
        if (view.cap() == null) return null;
        return decided("BRANCH_END", HunterGoalSource.BRANCH, List.of(from, center(view.cap())));
    }

    private List<HunterGroundPoint> courseRoute(HunterGroundPoint from, int goal) {
        List<HunterGroundPoint> path = new ArrayList<>(List.of(from));
        for (long cell : route.course.ahead(goal)) path.add(center(cell));
        return List.copyOf(path);
    }

    private List<HunterGroundPoint> held(HunterGroundPoint from, double risk, HunterGrid grid) {
        if (lastTarget != null && ahead(from, lastTarget, risk)) return List.of(from, lastTarget);
        return beyondKnown(from, risk, grid);
    }

    private List<HunterGroundPoint> beyondKnown(HunterGroundPoint from, double risk, HunterGrid grid) {
        HunterGroundPoint end = center(route.course.end());
        double direction = progress.tangentAt(end);
        double passed = Math.max(0, (from.x() - end.x()) * Math.cos(direction) + (from.z() - end.z()) * Math.sin(direction));
        double beyond = passed + risk + CELL_BLOCKS;
        HunterGroundPoint goal = new HunterGroundPoint(end.x() + Math.cos(direction) * beyond, end.z() + Math.sin(direction) * beyond);
        if (!ahead(from, goal, risk)) return null;
        for (long cell : HunterCrossedCells.between(chunks(end), chunks(goal))) if (!continuable(cell, grid)) return null;
        return List.of(from, end, goal);
    }

    private boolean continuable(long cell, HunterGrid grid) {
        HunterCellKnowledge knowledge = route.navigation.knowledge(grid, route.dimension(), cell);
        return !route.trailExclusions().forbidden(cell) && (knowledge.trail() || knowledge.open());
    }

    private List<HunterGroundPoint> aimed(List<HunterGroundPoint> path) {
        lastTarget = path.getLast();
        return path;
    }

    private HunterFollowGoal decided(String decision, HunterGoalSource source, List<HunterGroundPoint> path) {
        confirmable = decision.equals("ROUTE") || decision.equals("MAP") ? path : null;
        report(decision, path);
        return new HunterFollowGoal(source, path);
    }

    private void report(String decision, List<HunterGroundPoint> path) {
        HunterGroundPoint from = path.getFirst(), target = path.getLast();
        long cell = HunterCell.key((int) Math.floor(target.x() / CELL_BLOCKS), (int) Math.floor(target.z() / CELL_BLOCKS));
        track();
        if (decision.equals(reportedDecision) && cell == reportedCell && route.clockTick - reportedAt < REPORT_TICKS) return;
        reportedDecision = decision;
        reportedCell = cell;
        reportedAt = route.clockTick;
        route.runtime.log("FOLLOW_GOAL decision=" + decision + " target=" + Math.round(target.x()) + "," + Math.round(target.z())
            + " distance=" + Math.round(from.distanceTo(target)) + progression(target) + " baritone=" + (baritoneGoal == null ? "none"
            : baritoneGoal.toShortString() + " heldTicks=" + (route.clockTick - baritoneGoalAt)) + " search=[" + lastSearch + "]");
    }

    private String progression(HunterGroundPoint target) {
        if (progress == null) return "";
        return " abscissa=" + Math.round(progress.player()) + " ahead=" + Math.round(progress.of(target) - progress.player())
            + " confirmed=" + (confirmed == null ? "none" : String.valueOf(Math.round(reached())));
    }

    List<HunterGroundPoint> along(List<Long> cells, Sensors sensors) {
        return along(cells, new HunterGroundPoint(sensors.x(), sensors.z()));
    }

    private List<HunterGroundPoint> along(List<Long> cells, HunterGroundPoint from) {
        List<HunterGroundPoint> points = new ArrayList<>();
        points.add(from);
        int chosen = 1;
        double along = 0;
        double maximum = Math.min(MAX_CARROT_BLOCKS, route.trailFlightDistance());
        for (long cell : cells) {
            HunterGroundPoint point = center(cell);
            if (points.size() > 1) along += points.getLast().distanceTo(point);
            if (along > maximum && points.size() > 1) break;
            points.add(point);
            if (onTrail(from, point)) chosen = points.size() - 1;
        }
        return List.copyOf(points.subList(0, chosen + 1));
    }

    private static boolean ownedOrFree(String owner, String engaged) { return owner == null || owner.equals(engaged); }

    private static double reach(HunterGrid grid) { return grid.trailMap.width() / 2 + 1; }

    private static HunterGroundPoint chunks(HunterGroundPoint blocks) { return new HunterGroundPoint(blocks.x() / CELL_BLOCKS, blocks.z() / CELL_BLOCKS); }

    private static long cellOf(HunterGroundPoint chunks) { return HunterCell.key((int) Math.floor(chunks.x()), (int) Math.floor(chunks.z())); }

    private boolean onTrail(HunterGroundPoint from, HunterGroundPoint to) {
        HunterGrid grid = route.runtime.regions().grid();
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / CHORD_SAMPLE_BLOCKS));
        int entered = -1;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            BlockPos point = BlockPos.ofFloored(from.x() + (to.x() - from.x()) * t, route.player.feet().getY(),
                from.z() + (to.z() - from.z()) * t);
            if (!route.world.loaded(point)) return false;
            long cell = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
            if (route.navigation.knowledge(grid, route.dimension(), cell).trail()) entered = i;
            else if (entered >= 0) return false;
        }
        return entered >= 0;
    }

    private static HunterGroundPoint center(long cell) {
        return new HunterGroundPoint(HunterCell.x(cell) * (double) CELL_BLOCKS + CELL_CENTER,
            HunterCell.z(cell) * (double) CELL_BLOCKS + CELL_CENTER);
    }
}
