package com.hunterbuddy.behavior.hunter.route.pilot;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

final class HunterReturnPass {
    private final Set<String> arrivedThisPass = new HashSet<>();
    private final Set<String> skipNoted = new HashSet<>();
    private final Set<String> skipped = new HashSet<>();
    private int settleDepth;

    int depth() { return settleDepth; }

    <T> T run(Supplier<T> pass) {
        if (settleDepth++ == 0) {
            arrivedThisPass.clear();
            skipNoted.clear();
        }
        try { return pass.get(); }
        finally { settleDepth--; }
    }

    void arrive(String id) { arrivedThisPass.add(id); }

    boolean arrived(String id) { return arrivedThisPass.contains(id); }

    boolean noteSkipLogged(String id) { return skipNoted.add(id); }

    void restartSkips() { skipped.clear(); }

    void skip(String id) { skipped.add(id); }

    boolean skipped(String id) { return skipped.contains(id); }
}
