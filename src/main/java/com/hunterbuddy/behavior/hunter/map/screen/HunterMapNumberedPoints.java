package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasGroupLabel;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadge;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadges;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

public final class HunterMapNumberedPoints {
    public record Point(int number, String label, String markId, double dx, double dz, double distance) {}

    public record Listing(String scope, List<Point> points, int more) {}

    private HunterMapNumberedPoints() {}

    static Listing of(HunterAtlasBadges badges, HunterGroundPoint bot, Predicate<HunterAtlasData.Marker> acceptable, int limit, String scope) {
        List<Point> all = badges.placed().stream().filter(badge -> badges.number(badge) > 0).map(badge -> point(badges.number(badge), badge, bot, acceptable))
            .sorted(Comparator.comparingDouble(Point::distance)).toList();
        return new Listing(scope, all.subList(0, Math.min(limit, all.size())), Math.max(0, all.size() - limit));
    }

    private static Point point(int number, HunterAtlasBadge badge, HunterGroundPoint bot, Predicate<HunterAtlasData.Marker> acceptable) {
        double dx = badge.group().x() - bot.x(), dz = badge.group().z() - bot.z();
        String id = badge.group().marks().stream().filter(mark -> acceptable.test(mark.marker()))
            .min(Comparator.comparingDouble(mark -> Math.hypot(HunterCell.x(mark.cell()) + .5 - bot.x(), HunterCell.z(mark.cell()) + .5 - bot.z())))
            .map(HunterAtlasData.Mark::id).orElse(null);
        return new Point(number, HunterAtlasGroupLabel.badge(badge.group()).label(), id, dx, dz, Math.hypot(dx, dz));
    }
}
