package com.hunterbuddy.behavior.hunter.route.pilot;

import java.util.HashSet;
import java.util.Set;

final class HunterExitPeeks {
    private final Set<String> peekedExits = new HashSet<>();
    private final Set<String> peekBranches = new HashSet<>();
    private Peek peek;

    record Peek(String exit, String front, long started, String result, boolean received, int newExits) {
        boolean back() { return result != null; }
        String target() { return back() ? front : exit; }
        Peek returnToFront(String kind, boolean loaded, int discovered) { return new Peek(exit, front, started, kind, loaded, discovered); }
    }


    Peek current() { return peek; }
    boolean wasPeeked(String id) { return peekedExits.contains(id); }
    boolean retainsBranch(String id) { return peekBranches.contains(id); }
    void retainBranch(String id) { peekBranches.add(id); }
    void forgetBranch(String id) { peekBranches.remove(id); }
    void clear() { peek = null; }

    void reset() {
        peekedExits.clear();
        peekBranches.clear();
        peek = null;
    }

    void begin(String exit, String front, long tick) {
        peek = new Peek(exit, front, tick, null, false, 0);
        peekedExits.add(exit);
    }

    void returnToFront(String kind, boolean received, int discovered) {
        peek = peek.returnToFront(kind, received, discovered);
    }
}
