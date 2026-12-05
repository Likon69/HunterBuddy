package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterArrivalStored;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.List;
import java.util.Locale;

public final class HunterArrivalModern {
    static final int SECTORS = 8;

    private HunterArrivalModern() {}

    public static String line(HunterRoute route, HunterGrid grid) {
        HunterArrivalStored.Cells stored = HunterArrivalStored.around(route, grid);
        return text(stored.offsets(), stored.trails().size(), stored.viewRadius()) + " genStored=" + stored.generatedStored();
    }

    public static String text(List<int[]> offsets, int trails, int viewRadius) {
        if (offsets.isEmpty()) return "ARRIVAL_MODERN stored=0 farthest=0.0 medianRadius=0.0 outward=0@none trails=" + trails + " view=" + viewRadius
            + " outwardBySector=0/0/0/0/0/0/0/0 farthestBySector=0.0/0.0/0.0/0.0/0.0/0.0/0.0/0.0";
        double[] radii = offsets.stream().mapToDouble(offset -> Math.hypot(offset[0], offset[1])).sorted().toArray();
        double median = radii[radii.length / 2];
        double farthest = radii[radii.length - 1];
        int[] beyond = new int[SECTORS];
        double[] farthestBySector = new double[SECTORS];
        for (int[] offset : offsets) {
            double radius = Math.hypot(offset[0], offset[1]);
            int sector = sector(offset[0], offset[1]);
            if (radius > farthestBySector[sector]) farthestBySector[sector] = radius;
            if (radius > median) beyond[sector]++;
        }
        int best = 0;
        for (int sector = 1; sector < SECTORS; sector++) if (beyond[sector] > beyond[best]) best = sector;
        String where = beyond[best] == 0 ? "none" : String.valueOf(best * (360 / SECTORS));
        return String.format(Locale.ROOT, "ARRIVAL_MODERN stored=%d farthest=%.1f medianRadius=%.1f outward=%d@%s trails=%d view=%d outwardBySector=%s farthestBySector=%s",
            offsets.size(), farthest, median, beyond[best], where, trails, viewRadius, counts(beyond), distances(farthestBySector));
    }

    private static String counts(int[] values) {
        StringBuilder text = new StringBuilder();
        for (int value : values) text.append(text.length() == 0 ? "" : "/").append(value);
        return text.toString();
    }

    private static String distances(double[] values) {
        StringBuilder text = new StringBuilder();
        for (double value : values) text.append(text.length() == 0 ? "" : "/").append(String.format(Locale.ROOT, "%.1f", value));
        return text.toString();
    }

    private static int sector(int dx, int dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx));
        if (angle < 0) angle += 360;
        return (int) Math.floor((angle + 360.0 / SECTORS / 2) / (360.0 / SECTORS)) % SECTORS;
    }
}
