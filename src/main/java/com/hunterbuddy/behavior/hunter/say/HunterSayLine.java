package com.hunterbuddy.behavior.hunter.say;

import com.hunterbuddy.behavior.hunter.map.screen.HunterMapRemote;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class HunterSayLine {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,25}");
    private static final String PREFIX = "HunterBot: ";
    private static final String NO_POINT = "no-point-in-cell";
    private static final Map<String, String> WHAT = Map.ofEntries(Map.entry("open_map", "opening the map"), Map.entry("close_map", "closing the map"),
        Map.entry("zoom", "zoom"), Map.entry("look", "look"), Map.entry("pan", "pan"), Map.entry("point", "point"), Map.entry("unpoint", "remove point"),
        Map.entry("go_point", "go to point"), Map.entry("portal_here", "portal here"), Map.entry("land", "landing"), Map.entry("start", "starting"),
        Map.entry("show_nether", "showing the Nether"), Map.entry("show_overworld", "showing the Overworld"));
    private static final Map<String, String> REASON = Map.ofEntries(Map.entry("no-trail", "no trail in range"), Map.entry("not-nether", "not in the Nether"),
        Map.entry("no-obsidian", "no obsidian"), Map.entry("order-running", "an order is running"), Map.entry("too-soon", "too soon for a new crossing"),
        Map.entry("bad-cell", "no such cell"), Map.entry("not-trail-in-cell", "no trail in that cell"), Map.entry(NO_POINT, "no point there"),
        Map.entry("too-far", "too far from the bot"), Map.entry("zoom-in-first", "zoom in first"));
    private static final Set<String> WITH_CELL = Set.of("look", "zoom", "point", "unpoint");

    private HunterSayLine() {}

    public static void say(String kind, String name, String reason, String what, String cell, Integer number) {
        HunterSay.say(compose(kind, name, reason, what, cell, number));
    }

    private static String compose(String kind, String name, String reason, String what, String cell, Integer number) {
        if (name != null && !NAME.matcher(name).matches()) throw new IllegalArgumentException("invalid name");
        boolean cellAllowed = "accepted".equals(kind) && what != null && WITH_CELL.contains(what) || "refused".equals(kind) && NO_POINT.equals(reason);
        if (cell != null && !cellAllowed) throw new IllegalArgumentException("cell not accepted here");
        if (number != null && !("accepted".equals(kind) && "go_point".equals(what))) throw new IllegalArgumentException("n not accepted here");
        String place = cell == null ? number == null ? "" : " #" + number : " " + canonical(cell);
        return PREFIX + switch (kind) {
            case "hi" -> "hi " + named(name);
            case "accepted" -> named(name) + " \u2192 " + known(WHAT, what, "what") + place;
            case "refused" -> "can't, " + (NO_POINT.equals(reason) && cell != null ? "no point in " + canonical(cell) : known(REASON, reason, "reason"));
            case "busy" -> "wait, an order is running";
            case "forbidden" -> "I don't do that";
            case "unknown" -> "didn't get it, " + named(name);
            default -> throw new IllegalArgumentException("unknown kind");
        };
    }

    private static String canonical(String cell) {
        String name = HunterMapRemote.cellName(cell);
        if (name == null) throw new IllegalArgumentException("invalid cell");
        return name;
    }

    private static String named(String name) {
        if (name == null) throw new IllegalArgumentException("name required");
        return name;
    }

    private static String known(Map<String, String> table, String key, String field) {
        String text = key == null ? null : table.get(key);
        if (text == null) throw new IllegalArgumentException("invalid " + field);
        return text;
    }
}
