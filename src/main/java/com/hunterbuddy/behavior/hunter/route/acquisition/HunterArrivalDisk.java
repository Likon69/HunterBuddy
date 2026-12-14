package com.hunterbuddy.behavior.hunter.route.acquisition;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HunterArrivalDisk {
    public enum Kind { NONE, DISK, OUTGOING, UNDECIDABLE }

    public record Outcome(Kind kind, int stored, int connected, double radius, int outgoingSectors, int sector, int[] target) {
        public String would() {
            return switch (kind) {
                case OUTGOING -> "follow-the-trail";
                case DISK -> "return-through-the-portal";
                case NONE, UNDECIDABLE -> "current-behaviour";
            };
        }

        public String text() {
            return "result=" + kind.name().toLowerCase(java.util.Locale.ROOT) + " would=" + would() + " stored=" + stored + " connected=" + connected
                + " diskRadius=" + String.format(java.util.Locale.ROOT, "%.1f", radius) + " outgoingSectors=" + outgoingSectors
                + " sector=" + (sector < 0 ? "none" : String.valueOf(sector * (360 / SECTORS)));
        }
    }

    static final int SECTORS = 8;
    static final int SEED_CHUNKS = 1;

    private HunterArrivalDisk() {}

    static Set<Long> connected(List<int[]> stored, int band) {
        Set<Long> eligible = new HashSet<>();
        for (int[] offset : stored) eligible.add(key(offset[0], offset[1]));
        List<int[]> seeds = stored.stream().filter(offset -> Math.max(Math.abs(offset[0]), Math.abs(offset[1])) <= SEED_CHUNKS).toList();
        if (!seeds.isEmpty()) return spread(eligible, seeds);
        Set<Long> largest = new HashSet<>();
        for (int[] offset : stored) {
            if (largest.contains(key(offset[0], offset[1]))) continue;
            Set<Long> component = spread(eligible, List.<int[]>of(offset));
            if (component.size() > largest.size() && span(component) >= band) largest = component;
        }
        return largest;
    }

    private static int span(Set<Long> cells) {
        var x = cells.stream().mapToInt(cell -> (int) (cell >> 32)).summaryStatistics();
        var z = cells.stream().mapToInt(Long::intValue).summaryStatistics();
        return Math.max(x.getMax() - x.getMin(), z.getMax() - z.getMin());
    }

    private static Set<Long> spread(Set<Long> eligible, List<int[]> seeds) {
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        Set<Long> disk = new HashSet<>();
        for (int[] offset : seeds) if (disk.add(key(offset[0], offset[1]))) queue.add(offset);
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long next = key(at[0] + dx, at[1] + dz);
                if (eligible.contains(next) && disk.add(next)) queue.add(new int[] {at[0] + dx, at[1] + dz});
            }
        }
        return disk;
    }

    static boolean inside(Set<Long> disk, int dx, int dz) { return disk.contains(key(dx, dz)); }

    public static Outcome decide(List<int[]> stored, boolean viewReady, int viewRadius, int margin, double preferredBearing) {
        if (!viewReady) return new Outcome(Kind.UNDECIDABLE, stored.size(), 0, 0, 0, -1, null);
        Set<Long> disk = connected(stored, margin);
        if (disk.isEmpty()) return new Outcome(Kind.NONE, stored.size(), 0, 0, 0, -1, null);
        double[] farthest = new double[SECTORS];
        for (long cell : disk) {
            int dx = (int) (cell >> 32), dz = (int) cell;
            farthest[sector(dx, dz)] = Math.max(farthest[sector(dx, dz)], Math.hypot(dx, dz));
        }
        double[] sorted = farthest.clone();
        Arrays.sort(sorted);
        double radius = sorted[SECTORS / 2];
        if (radius + margin > viewRadius) return new Outcome(Kind.UNDECIDABLE, stored.size(), disk.size(), radius, 0, -1, null);
        int outgoing = 0;
        int best = -1;
        for (int sector = 0; sector < SECTORS; sector++) {
            if (farthest[sector] < radius + margin) continue;
            outgoing++;
            if (best < 0 || apart(sector, preferredBearing) < apart(best, preferredBearing)) best = sector;
        }
        if (best < 0) return new Outcome(Kind.DISK, stored.size(), disk.size(), radius, 0, -1, null);
        int[] target = null;
        double nearest = Double.MAX_VALUE;
        for (long cell : disk) {
            int dx = (int) (cell >> 32), dz = (int) cell;
            double distance = Math.hypot(dx, dz);
            if (sector(dx, dz) == best && distance >= radius + margin && distance < nearest) { nearest = distance; target = new int[] {dx, dz}; }
        }
        return new Outcome(Kind.OUTGOING, stored.size(), disk.size(), radius, outgoing, best, target);
    }

    private static long key(int dx, int dz) { return ((long) dx << 32) | (dz & 0xffffffffL); }

    static int sector(int dx, int dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx));
        if (angle < 0) angle += 360;
        return (int) Math.floor((angle + 360.0 / SECTORS / 2) / (360.0 / SECTORS)) % SECTORS;
    }

    private static double apart(int sector, double bearing) {
        double centre = Math.toRadians(sector * (360.0 / SECTORS));
        return Math.abs(Math.IEEEremainder(centre - bearing, 2 * Math.PI));
    }
}
