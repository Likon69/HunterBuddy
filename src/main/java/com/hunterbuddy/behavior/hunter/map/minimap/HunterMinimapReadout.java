package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapSessionText;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class HunterMinimapReadout {
    public enum Status {
        FOLLOWING("Following", "Following"), CROSS_FOLLOW("Cross-follow", "Line"), CROSSING("Crossing", "Crossing"), RETURNING("Returning", "Returning"), WAITING("Waiting", "Waiting"),
        PAUSED("Bot: paused", "Paused"), LANDING("Landing…", "Landing"), OFF("Bot: stopped", "Stopped");
        private final String label;
        private final String compactLabel;
        Status(String label, String compactLabel) {
            this.label = label;
            this.compactLabel = compactLabel;
        }
        public String label() { return label; }
        public String compactLabel() { return compactLabel; }
    }

    public record Player(HunterDimension dimension, HunterGroundPoint position, double yaw) {}
    public record Flags(HunterBotStatus status, boolean refused, HunterTally.Report session) {}
    public record View(Status status, String reason, HunterDimension dimension, int coverage, boolean hasGoal, List<String> distanceVariants, List<String> sessionVariants, boolean refused) {
        public boolean showsCoverage() { return coverage >= 0; }
        public String dimensionLabel() { return dimension == null ? "Unknown" : dimension == HunterDimension.NETHER ? "Nether" : "Overworld"; }
    }

    private static final long REFRESH_NANOS = 200_000_000L;
    private static final int MAX_PERCENT = 100;
    private long refreshAt;
    private View current;

    public boolean due(long now) { return current == null || now >= refreshAt; }

    public boolean changed(HunterActivity activity, HunterBotStatus botStatus) {
        Status status = status(activity, botStatus);
        return current == null || current.status() != status || !Objects.equals(current.reason(), reason(activity, status));
    }

    public View current() { return current; }

    public void clear() { current = null; refreshAt = 0; }

    public void refresh(long now, HunterActivity activity, Player player, Flags flags) {
        current = of(activity, player, flags);
        refreshAt = now + REFRESH_NANOS;
    }

    static View of(HunterActivity activity, Player player, Flags flags) {
        Status status = status(activity, flags.status());
        boolean local = player.dimension() != null && activity.dimension() == player.dimension();
        int coverage = local && activity.mode() == HunterActivity.Mode.LINE && activity.coverage() >= 0
            ? Math.min(MAX_PERCENT, activity.coverage()) : HunterActivity.NO_COVERAGE;
        var goal = local ? activity.goal() : null;
        double dx = goal == null ? 0 : goal.x() - player.position().x();
        double dz = goal == null ? 0 : goal.z() - player.position().z();
        String distance = goal == null ? "-- ch" : String.format(Locale.ROOT, "%.1f ch", Math.hypot(dx, dz));
        return new View(status, reason(activity, status), player.dimension(), coverage, goal != null, HunterMinimapPlan.distanceVariants(distance), HunterMapSessionText.variants(flags.session()), flags.refused());
    }

    private static String reason(HunterActivity activity, Status status) {
        return (status == Status.RETURNING || status == Status.WAITING) && activity.knownReason() ? activity.reason() : null;
    }

    private static Status status(HunterActivity activity, HunterBotStatus botStatus) {
        return switch (botStatus) {
            case OFF -> Status.OFF;
            case PAUSED -> Status.PAUSED;
            case LANDING -> Status.LANDING;
            case RUNNING -> status(activity.mode());
        };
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
