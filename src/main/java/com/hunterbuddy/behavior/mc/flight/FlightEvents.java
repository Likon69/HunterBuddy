package com.hunterbuddy.behavior.mc.flight;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

public final class FlightEvents {
    private static final int KEPT = 24;
    private static final Deque<Event> EVENTS = new ArrayDeque<>();

    private record Event(long atMs, String text) {}

    private FlightEvents() {}

    public static synchronized void note(String what) {
        String caller = StackWalker.getInstance().walk(frames -> frames.skip(2).filter(frame -> !frame.getClassName().endsWith("FlightEvents"))
            .findFirst().map(frame -> frame.getClassName().substring(frame.getClassName().lastIndexOf('.') + 1) + "." + frame.getMethodName()).orElse("?"));
        if (EVENTS.size() == KEPT) EVENTS.removeFirst();
        EVENTS.addLast(new Event(System.currentTimeMillis(), what + "@" + caller));
    }

    public static synchronized String recent(long windowMs) {
        long now = System.currentTimeMillis();
        StringBuilder text = new StringBuilder();
        for (Event event : EVENTS) {
            if (now - event.atMs() > windowMs) continue;
            if (text.length() > 0) text.append("; ");
            text.append(String.format(Locale.ROOT, "-%dms %s", now - event.atMs(), event.text()));
        }
        return text.length() == 0 ? "none" : text.toString();
    }
}
