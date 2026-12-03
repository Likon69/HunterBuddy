package com.hunterbuddy.behavior.hunter.memory.regions;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

final class HunterBitsScope {
    record Scope(Set<Long> regions, Set<String> owned, Set<String> ownerUnknown) {
        boolean full() { return !ownerUnknown.isEmpty(); }
    }

    private HunterBitsScope() {}

    static Scope of(Collection<String> ids, Function<String, Set<Long>> indexed, Function<String, Long> owner) {
        Set<Long> regions = new HashSet<>();
        Set<String> owned = new HashSet<>();
        Set<String> ownerUnknown = new HashSet<>();
        for (String id : ids) {
            Long own = owner.apply(id);
            if (own == null) {
                ownerUnknown.add(id);
                continue;
            }
            owned.add(id);
            regions.add(own);
            regions.addAll(indexed.apply(id));
        }
        return new Scope(Set.copyOf(regions), Set.copyOf(owned), Set.copyOf(ownerUnknown));
    }
}
