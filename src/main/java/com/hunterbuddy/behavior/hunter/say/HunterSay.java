package com.hunterbuddy.behavior.hunter.say;

public final class HunterSay {
    private record Line(String text, long postedAt) {}

    private static volatile Line line;

    private HunterSay() {}

    static void say(String text) { line = new Line(text, System.nanoTime()); }

    public static String shown(long maxAgeNanos) {
        Line current = line;
        return current == null || System.nanoTime() - current.postedAt() >= maxAgeNanos ? null : current.text();
    }
}
