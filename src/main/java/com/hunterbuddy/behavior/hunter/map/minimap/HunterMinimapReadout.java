package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapSessionText;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.Locale;

public final class HunterMinimapReadout {
    public enum Status {
        FOLLOWING("Following"), CROSS_FOLLOW("Cross-follow"), CROSSING("Crossing"), RETURNING("Returning"), WAITING("Waiting"), PAUSED("Paused"), LANDING("Landing…"), OFF("Stopped");
        private final String label;
        Status(String label) { this.label = label; }
        public String label() { return label; }
    }

    public record Player(HunterDimension dimension, HunterGroundPoint position, double yaw) {}
    public record Flags(HunterBotStatus status, boolean refused, HunterTally.Report session) {}
    public record View(Status status, HunterDimension dimension, int coverage, String distance, String session, boolean refused) {
        public boolean showsCoverage() { return coverage >= 0; }
        public String dimensionLabel() { return dimension == null ? "Unknown" : dimension == HunterDimension.NETHER ? "Nether" : "Overworld"; }
    }

    private static final long REFRESH_NANOS = 200_000_000L;
    private static final int MAX_PERCENT = 100;
    private long refreshAt;
    private View current;

    public boolean due(long now) { return current == null || now >= refreshAt; }

    public View current() { return current; }

    public void clear() { current = null; refreshAt = 0; }

    public void refresh(long now, HunterActivity activity, Player player, Flags flags) {
        current = of(activity, player, flags);
        refreshAt = now + REFRESH_NANOS;
    }

    static View of(HunterActivity activity, Player player, Flags flags) {
        Status status = switch (flags.status()) {
            case OFF -> Status.OFF;
            case PAUSED -> Status.PAUSED;
            case LANDING -> Status.LANDING;
            case RUNNING -> status(activity.mode());
        };
        boolean local = player.dimension() != null && activity.dimension() == player.dimension();
        int coverage = local && activity.mode() == HunterActivity.Mode.LINE && activity.coverage() >= 0
            ? Math.min(MAX_PERCENT, activity.coverage()) : HunterActivity.NO_COVERAGE;
        var goal = local ? activity.goal() : null;
        double dx = goal == null ? 0 : goal.x() - player.position().x();
        double dz = goal == null ? 0 : goal.z() - player.position().z();
        String distance = goal == null ? "-- ch" : String.format(Locale.ROOT, "%.1f ch", Math.hypot(dx, dz));
        return new View(status, player.dimension(), coverage, distance, HunterMapSessionText.compact(flags.session()), flags.refused());
    }

    private static Status status(HunterActivity.Mode mode) {
        return switch (mode) {
            case FOLLOWING -> Status.FOLLOWING;
            case LINE -> Status.CROSS_FOLLOW;
            case CROSSING -> Status.CROSSING;
            case RETURNING -> Status.RETURNING;
            case WAITING -> Status.WAITING;
        };
    }

}
