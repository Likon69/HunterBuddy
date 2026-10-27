package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
    private static final double BEHIND_ANGLE = Math.toRadians(110);
    private static final long REPORT_TICKS = 40;
    private final HunterRoute route;
    private final HunterCourseSearch search = new HunterCourseSearch();
    private HunterGroundPoint lastTarget;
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
        lastSearch = "skipped";
        HunterFollowGoal followed = view == null || grid == null ? null : followed(sensors, view, grid);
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
        HunterGroundPoint from = new HunterGroundPoint(sensors.x(), sensors.z());
        double risk = HunterTrailCourse.landingRisk(sensors, route.settings);
        follow(view, grid, from);
        int goal = route.course.goal(chunks(from), risk / CELL_BLOCKS);
        route.course.judge();
        if (goal != HunterCourse.NONE) return decided("ROUTE", HunterGoalSource.AHEAD, aimed(courseRoute(from, goal)));
        double direction = direction(view, grid);
        List<HunterGroundPoint> held = route.course.continuing() ? held(from, direction, risk, grid) : null;
        if (held != null) return decided("HOLD", HunterGoalSource.AHEAD, held);
        if (route.modernTrail.probesConfirmed(route)) return ended(from, view, grid);
        HunterGroundPoint mapTarget = view.target() == null ? null : center(view.target());
        if (mapTarget != null && ahead(mapTarget, from, direction, risk)) return decided("MAP", HunterGoalSource.BRANCH, List.of(from, mapTarget));
        return null;
    }

    private void follow(HunterMapView view, HunterGrid grid, HunterGroundPoint from) {
        HunterCourse course = route.course;
        HunterGroundPoint here = chunks(from);
        String engaged = grid.trailMap.engaged();
        if (course.empty() || !course.belongsTo(engaged) || !course.near(here, HunterCourseSearch.VIEW_CHUNKS)) {
            course.seed(engaged, cellOf(here));
            lastTarget = null;
        }
        course.advance(here);
        HunterCourseSearch.Found found = search.extend(course, rules(view, grid, here), fallbackHeading(view, grid));
        course.extend(found.chain(), found.open());
        lastSearch = "course=" + course.size() + " index=" + course.index() + " added=" + found.chain().size() + " open=" + found.open();
    }

    private HunterCourseSearch.Rules rules(HunterMapView view, HunterGrid grid, HunterGroundPoint here) {
        HunterTrailExclusions exclusions = route.trailExclusions();
        Set<Long> onLine = new HashSet<>(view.flightLine(KNOWN_LOOKAHEAD_CHUNKS));
        String engaged = grid.trailMap.engaged();
        int maxGap = Math.max(1, (int) Math.ceil(grid.trailMap.width() / 2));
        return new HunterCourseSearch.Rules(cell -> route.navigation.knowledge(grid, route.dimension(), cell),
            cell -> !exclusions.forbidden(cell) && (ownedOrFree(grid.trailMap.owner(cell), engaged) || onLine.contains(cell)),
            cell -> grid.trailMap.followed(cell, grid.trailMap.width()), exclusions::allowedStep, cellOf(here), maxGap, reach(grid));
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

    private List<HunterGroundPoint> held(HunterGroundPoint from, double direction, double risk, HunterGrid grid) {
        if (lastTarget != null && ahead(lastTarget, from, direction, risk)) return List.of(from, lastTarget);
        return beyondKnown(from, direction, risk, grid);
    }

    private List<HunterGroundPoint> beyondKnown(HunterGroundPoint from, double direction, double risk, HunterGrid grid) {
        HunterGroundPoint end = center(route.course.end());
        double passed = Math.max(0, (from.x() - end.x()) * Math.cos(direction) + (from.z() - end.z()) * Math.sin(direction));
        double beyond = passed + risk + CELL_BLOCKS;
        HunterGroundPoint goal = new HunterGroundPoint(end.x() + Math.cos(direction) * beyond, end.z() + Math.sin(direction) * beyond);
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
        report(decision, path);
        return new HunterFollowGoal(source, path);
    }

    private void report(String decision, List<HunterGroundPoint> path) {
        HunterGroundPoint from = path.getFirst(), target = path.getLast();
        long cell = HunterCell.key((int) Math.floor(target.x() / CELL_BLOCKS), (int) Math.floor(target.z() / CELL_BLOCKS));
        BlockPos sent = route.baritone.elytraDestination();
        if (sent == null ? baritoneGoal != null : !sent.equals(baritoneGoal)) {
            baritoneGoal = sent;
            baritoneGoalAt = route.clockTick;
        }
        if (decision.equals(reportedDecision) && cell == reportedCell && route.clockTick - reportedAt < REPORT_TICKS) return;
        reportedDecision = decision;
        reportedCell = cell;
        reportedAt = route.clockTick;
        route.runtime.log("FOLLOW_GOAL decision=" + decision + " target=" + Math.round(target.x()) + "," + Math.round(target.z())
            + " distance=" + Math.round(from.distanceTo(target)) + " baritone=" + (sent == null ? "none" : sent.toShortString()
            + " heldTicks=" + (route.clockTick - baritoneGoalAt)) + " search=[" + lastSearch + "]");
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

    private static boolean ahead(HunterGroundPoint point, HunterGroundPoint from, double direction, double risk) {
        return from.distanceTo(point) > risk && !behind(point, from, direction);
    }

    private static boolean behind(HunterGroundPoint point, HunterGroundPoint from, double direction) {
        double angle = Math.atan2(point.z() - from.z(), point.x() - from.x());
        return Math.abs(Math.IEEEremainder(angle - direction, 2 * Math.PI)) > BEHIND_ANGLE;
    }

    private double direction(HunterMapView view, HunterGrid grid) {
        double tangent = route.course.tangent();
        return Double.isFinite(tangent) ? tangent : fallbackHeading(view, grid);
    }

    private double fallbackHeading(HunterMapView view, HunterGrid grid) {
        double travel = grid.trailMap.travelHeading();
        if (Double.isFinite(travel)) return travel;
        return Double.isFinite(view.averageHeading()) ? view.averageHeading() : route.modernTrail.steadyHeading();
    }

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
