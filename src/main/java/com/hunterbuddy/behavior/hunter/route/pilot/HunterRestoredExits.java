package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class HunterRestoredExits {
    private final Set<String> restored = new HashSet<>();
    private final Consumer<String> log;
    private boolean captured;
    private boolean released;

    HunterRestoredExits(Consumer<String> log) { this.log = log; }

    List<HunterExit> withoutRestored(List<HunterExit> open, boolean branchFollowed, boolean stateRestored) {
        if (released) return open;
        if (!stateRestored) return List.of();
        if (branchFollowed) {
            released = true;
            return open;
        }
        if (!captured) {
            captured = true;
            open.forEach(exit -> restored.add(exit.id()));
            log.accept("START_IGNORED_RESTORED_EXITS count=" + restored.size());
        }
        return open.stream().filter(exit -> !restored.contains(exit.id())).toList();
    }
}
