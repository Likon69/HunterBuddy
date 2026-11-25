package com.hunterbuddy.behavior.hunter.route.pilot;

import java.util.HashSet;
import java.util.Set;

final class HunterNewExits {
    private final Set<String> newExits = new HashSet<>();

    boolean contains(String id) { return newExits.contains(id); }

    void note(String id) { newExits.add(id); }

    void clear() { newExits.clear(); }
}
