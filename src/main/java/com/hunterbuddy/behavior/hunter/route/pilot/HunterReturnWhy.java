package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;

final class HunterReturnWhy {
    private static final int NOT_EVALUATED = -1;

    private String cause = "closed";
    private HunterFrontPath.Census census = HunterFrontPath.NONE;
    private int depth;
    private boolean entered;
    private boolean departing;
    private boolean peek;
    private boolean forced;
    private boolean crossing;
    private boolean arrived;
    private boolean kept;
    private boolean returning;
    private String known = "";
    private int ahead = NOT_EVALUATED;
    private boolean picked;
    private long gap = NOT_EVALUATED;
    private Boolean gliding;
    private long trail = NOT_EVALUATED;
    private String behind = "na";
    private int candidates = NOT_EVALUATED;
    private int midView;

    String cause() { return cause; }

    HunterFrontPath.Census census() { return census; }

    void begin(String cause, HunterFrontPath.Census census, int depth, boolean entered, boolean departing, boolean peek, boolean forced, boolean crossing) {
        this.cause = cause;
        this.census = census;
        this.depth = depth;
        this.entered = entered;
        this.departing = departing;
        this.peek = peek;
        this.forced = forced;
        this.crossing = crossing;
        arrived = false;
        kept = false;
        returning = false;
        known = "";
        ahead = NOT_EVALUATED;
        picked = false;
        gap = NOT_EVALUATED;
        gliding = null;
        trail = NOT_EVALUATED;
        behind = "na";
        candidates = NOT_EVALUATED;
    }

    void arrival(boolean arrived, boolean kept, boolean returning) {
        this.arrived = arrived;
        this.kept = kept;
        this.returning = returning;
    }

    void known(String stopped) { known = stopped; }

    void ahead(int count, boolean picked) {
        ahead = count;
        this.picked = picked;
    }

    void gap(long unknown) { gap = unknown; }

    void gliding(boolean gliding) { this.gliding = gliding; }

    void trail(long trail) { this.trail = trail; }

    void behind(boolean applies, boolean found) { behind = !applies ? "off" : found ? "taken" : "none"; }

    void candidates(int count) { candidates = count; }

    void midView(int blocks) { midView = blocks; }

    String text() {
        return "RETURN_WHY cause=" + cause + " depth=" + depth + " entered=" + entered + " returning=" + returning + " departing=" + departing
            + " peek=" + peek + " forced=" + forced + " crossing=" + crossing + " arrived=" + arrived + " kept=" + kept
            + " known=" + (known.isEmpty() ? "none" : known) + " ahead=" + (ahead == NOT_EVALUATED ? "na" : ahead + ":" + (picked ? "picked" : "none"))
            + " gap=" + number(gap) + " gliding=" + (gliding == null ? "na" : gliding) + " trail=" + number(trail) + " behind=" + behind
            + " candidates=" + number(candidates) + " midView=" + midView
            + " view=" + census.view() + " far=" + census.far() + " edges=" + census.edges() + " visited=" + census.visited();
    }

    String screen() {
        StringBuilder line = new StringBuilder("Turning back: ").append(switch (cause) {
            case "closed" -> "trail closed here";
            case "dead-end" -> "dead end";
            case "order" -> "order";
            case "peek" -> "peek at an exit";
            case "kept" -> "kept return";
            default -> cause;
        });
        if (trail != NOT_EVALUATED) line.append(", trail ahead ").append(trail);
        if (gap != NOT_EVALUATED) line.append(", not received ").append(gap);
        if (candidates != NOT_EVALUATED) line.append(", exits ").append(candidates);
        return line.toString();
    }

    private static String number(long value) { return value == NOT_EVALUATED ? "na" : Long.toString(value); }
}
