package com.hunterbuddy.behavior.hunter.journal.activity;

public record HunterInfoRow(String label, String value, Level level) {
    public enum Level { PLAIN, GOOD, WARN, BAD, HEADING }

    public static HunterInfoRow heading(String title) { return new HunterInfoRow(title, "", Level.HEADING); }
    public static HunterInfoRow plain(String label, String value) { return new HunterInfoRow(label, value, Level.PLAIN); }

    public boolean heading() { return level == Level.HEADING; }
}
