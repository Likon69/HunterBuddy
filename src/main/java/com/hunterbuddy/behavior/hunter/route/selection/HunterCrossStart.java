package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.LongPredicate;

final class HunterCrossStart {
    record Pick(String trackId, String end, HunterGroundPoint point, double distance) {}

    record Start(long cell, String branch, Pick end) {}

    private HunterCrossStart() {}

    static Pick nearestEnd(List<HunterLineTrack> tracks, HunterGroundPoint bot, double toDeparture) {
        Pick best = null;
        for (HunterLineTrack track : tracks) {
            if (track.vertices().isEmpty()) continue;
            best = closer(best, track.id(), "first", track.vertices().getFirst(), bot, toDeparture);
            best = closer(best, track.id(), "last", track.vertices().getLast(), bot, toDeparture);
        }
        return best;
    }

    static Start choose(HunterRoute route, HunterSelectionPlanner.Plan planned, LongPredicate trail) {
        HunterGroundPoint bot = new HunterGroundPoint(route.player().x() / 16, route.player().z() / 16);
        Pick end = nearestEnd(planned.tracks(), bot, 1 / route.session().dimension().project(1));
        if (end == null) return null;
        OptionalLong cell = HunterNearestBandCell.of(planned.band(), end.point().x(), end.point().z(), trail);
        if (cell.isEmpty()) return null;
        String branch = planned.chains().stream().filter(chain -> chain.band().contains(cell.getAsLong())).map(HunterSelectionChains.Chain::id).findFirst().orElse(null);
        return branch == null ? null : new Start(cell.getAsLong(), branch, end);
    }

    private static Pick closer(Pick best, String id, String end, long cell, HunterGroundPoint bot, double toDeparture) {
        HunterGroundPoint point = new HunterGroundPoint((HunterCell.x(cell) + 0.5) * toDeparture, (HunterCell.z(cell) + 0.5) * toDeparture);
        double distance = Math.hypot(point.x() - bot.x(), point.z() - bot.z());
        return best == null || distance < best.distance() ? new Pick(id, end, point, distance) : best;
    }
}
