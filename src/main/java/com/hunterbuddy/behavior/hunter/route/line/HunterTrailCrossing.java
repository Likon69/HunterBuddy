package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterLineZone;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterLineTrails;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

final class HunterTrailCrossing {
    private final HunterLineRun line;
    private final HunterPortalJudge judge;
    private final HunterLineDetour detour;
    private final HunterRouteRuntime runtime;
    private final HunterSettings settings;

    HunterTrailCrossing(HunterLineRun line, HunterPortalJudge judge, HunterLineDetour detour, HunterRouteRuntime runtime, HunterSettings settings) {
        this.line = line;
        this.judge = judge;
        this.detour = detour;
        this.runtime = runtime;
        this.settings = settings;
    }

    void decide(HunterGrid grid, List<HunterLineTrails.Crossing> crossings) {
        Map<String, List<HunterLineTrails.Crossing>> byBranch = new LinkedHashMap<>();
        for (HunterLineTrails.Crossing crossing : crossings) byBranch.computeIfAbsent(crossing.branch(), id -> new ArrayList<>()).add(crossing);
        byBranch.forEach((branch, sides) -> decide(grid, branch, sides));
    }

    private void decide(HunterGrid grid, String branch, List<HunterLineTrails.Crossing> sides) {
        if (line.plannedTracks().stream().anyMatch(track -> track.id().equals(branch))) {
            log(branch, 0, 0, "no", "part-of-line");
            return;
        }
        HunterDimension dimension = line.lineDimension();
        String server = runtime.world().server();
        HunterLineTrails.Crossing best = sides.stream().max(Comparator.comparingLong(side -> unflown(grid, side, dimension, server, true))).orElseThrow();
        long outside = unflown(grid, best, dimension, server, true);
        if (outside == 0) {
            log(branch, best.fragment().size(), 0, "no", unflown(grid, best, dimension, server, false) > 0 ? "inside-line-zone" : "already-flown");
            return;
        }
        if (!detour.mayFollow(settings.integer("lead-max-follows"))) {
            log(branch, best.fragment().size(), outside, "no", detour.held() || detour.requested() ? "detour-held" : "max-follows");
            return;
        }
        List<Long> fragment = best.fragment();
        double heading = HunterPolyline.startTangent(fragment);
        detour.request("line-trail:" + branch, judge.crossed(grid, dimension, fragment.getFirst(), fragment.get(1), heading,
            (int) Math.ceil(best.width() / 2) + 1), heading);
        log(branch, fragment.size(), outside, "yes", "crossed");
    }

    private long unflown(HunterGrid grid, HunterLineTrails.Crossing side, HunterDimension dimension, String server, boolean outsideZone) {
        return side.fragment().stream().filter(cell -> !grid.wasFlown(cell) && (!outsideZone || !HunterLineZone.contains(server, dimension, cell))).count();
    }

    private void log(String branch, int cells, long unflown, String follow, String reason) {
        runtime.log("LINE_TRAIL_CROSS branch=" + branch + " cells=" + cells + " unflown=" + unflown + " follow=" + follow + " reason=" + reason);
    }
}
