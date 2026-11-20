package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.Objects;

final class HunterPilotProgress {
    private final HunterRoute route;
    private final HunterPilot pilot;
    private long stableSince = -1;
    private long stableRevision = -1;
    private Long stableEnd;
    private HunterGroundPoint stablePlayer;
    private long waitSince = -1;
    private long waitSeenAt = -1;
    private long waitRevision = -1;
    private Long waitEnd;
    private HunterGroundPoint waitPlayer;

    HunterPilotProgress(HunterRoute route, HunterPilot pilot) {
        this.route = route;
        this.pilot = pilot;
    }

    void noteMovement(Sensors sensors) {
        HunterGroundPoint here = new HunterGroundPoint(sensors.x() / HunterPilot.CELL_BLOCKS, sensors.z() / HunterPilot.CELL_BLOCKS);
        if (stablePlayer == null || here.distanceTo(stablePlayer) * HunterPilot.CELL_BLOCKS <= route.settings().integer("stalled-move-blocks")) return;
        stableSince = route.runState().clockTick();
        stablePlayer = here;
    }

    void trackStall() {
        HunterGroundPoint player = pilot.currentPosition();
        HunterGrid grid = pilot.currentGrid();
        HunterCourse course = pilot.course();
        boolean arrived = pilot.grounded() && pilot.hasReachedGoals() && player.distanceTo(HunterPolyline.point(course.end())) <= grid.trailMap.width() / 2 + 1;
        boolean unmoved = stablePlayer != null && player.distanceTo(stablePlayer) * HunterPilot.CELL_BLOCKS <= route.settings().integer("stalled-move-blocks");
        boolean unchanged = unmoved && Objects.equals(stableEnd, course.end()) && stableRevision == grid.perceptionRevision();
        if (!arrived || !unchanged || stableSince < 0) {
            stableSince = route.runState().clockTick();
            stablePlayer = player;
        }
        stableEnd = course.end();
        stableRevision = grid.perceptionRevision();
    }

    void trackWait() {
        HunterGroundPoint player = pilot.currentPosition();
        boolean continuing = pilot.waitingForPerception() && waitPlayer != null && route.runState().clockTick() - waitSeenAt <= 1
            && player.distanceTo(waitPlayer) * HunterPilot.CELL_BLOCKS <= route.settings().integer("stalled-move-blocks")
            && Objects.equals(waitEnd, pilot.course().end()) && waitRevision == pilot.currentGrid().perceptionRevision();
        long tick = route.runState().clockTick();
        HunterSettings settings = route.settings();
        waitSeenAt = tick;
        if (!continuing) {
            waitSince = tick;
            waitPlayer = player;
            waitEnd = pilot.course().end();
            waitRevision = pilot.currentGrid().perceptionRevision();
            return;
        }
        if (tick - waitSince < settings.integer("stalled-wait-ticks")) return;
        waitSince = tick;
        if (route.acquisition().knownGroupAvailable()) {
            route.session().suspendForMissingData(waitRevision);
            return;
        }
        route.runtime().log("PERCEPTION_WAIT tick=" + tick + " player=" + HunterPilot.describe(HunterPilot.cellOf(player)) + " revision=" + waitRevision
            + " reason=data-unavailable alternative=none action=wait backoff=" + settings.integer("stalled-wait-ticks"));
    }

    void restartStall() { stableSince = route.runState().clockTick(); }

    int stalledTicks() {
        if (pilot.lastEvaluationTick() < route.runState().clockTick() - 1) return 0;
        return stableSince < 0 ? 0 : (int) (route.runState().clockTick() - stableSince);
    }
}
