package com.hunterbuddy.behavior.hunter.trail.navigation;

public record HunterFrontier(String id, String node, String segment, long target, double heading,
                             double priority, long discoveredAt) {
    private static final String AREA_EXIT = "area-return:";

    public static String areaExitId(String exit) { return AREA_EXIT + exit; }

    public static boolean isAreaExit(String id) { return id.startsWith(AREA_EXIT); }

    public String areaExit() { return id.substring(AREA_EXIT.length()); }
}
