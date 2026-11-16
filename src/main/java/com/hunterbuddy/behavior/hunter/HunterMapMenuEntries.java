package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.ArrayList;
import java.util.List;

final class HunterMapMenuEntries {
    interface Actions {
        void explore(HunterAtlasData.Line line);
        void cancel();
        void center();
        void fit();
        String dimensionsLabel();
        void cycleDimensions();
        void copy(HunterAtlasTarget target);
    }

    record Entry(String label, Runnable action) {}

    private HunterMapMenuEntries() {}

    static List<Entry> of(HunterAtlasTarget target, Actions actions) {
        List<Entry> entries = new ArrayList<>(specific(target, actions));
        entries.add(new Entry("Copy coordinates", () -> actions.copy(target)));
        return entries.stream().map(entry -> logged(target, entry)).toList();
    }

    private static List<Entry> specific(HunterAtlasTarget target, Actions actions) {
        return switch (target.kind()) {
            case MARK -> List.of();
            case BRANCH -> List.of(new Entry("Explore branch", () -> actions.explore(target.line())), new Entry("Cancel order", actions::cancel));
            case EMPTY -> List.of(new Entry("Center on me", actions::center), new Entry("Fit atlas", actions::fit),
                new Entry("Dimensions: " + actions.dimensionsLabel(), actions::cycleDimensions));
        };
    }

    private static Entry logged(HunterAtlasTarget target, Entry entry) {
        return new Entry(entry.label(), () -> {
            HunterBuddyAddon.LOG.info("HunterBot MAP_MENU target=" + target.kind() + " entry=" + entry.label());
            entry.action().run();
        });
    }
}
