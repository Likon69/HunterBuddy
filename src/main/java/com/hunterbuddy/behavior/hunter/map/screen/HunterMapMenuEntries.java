package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import java.util.ArrayList;
import java.util.List;

final class HunterMapMenuEntries {
    interface Actions {
        void explore(HunterAtlasData.Line line);
        void forget(HunterAtlasData.Mark mark);
        void go(HunterAtlasData.Mark mark);
        void goCell(HunterAtlasTarget target);
        void land();
        String crossLabel(HunterAtlasData.Mark mark);
        String crossCellLabel(HunterAtlasTarget target);
        void crossCell(HunterAtlasTarget target);
        void crossPortal(HunterAtlasData.Mark mark);
        String forgetExploredLabel();
        void forgetExplored();
        boolean orderActive();
        String forgetVisibleLabel();
        void forgetVisible();
        int selectedPointCount();
        String forgetSelectedLabel();
        void forgetSelected();
        void cancel();
        void center();
        void fit();
        String dimensionsLabel();
        void cycleDimensions();
        String copyLabel();
        void copy(HunterAtlasTarget target);
        int selectionCount();
        void followSelection();
        void crossFollowSelection();
        String crossFollowLabel();
    }

    record Entry(String label, Runnable action) {}

    private HunterMapMenuEntries() {}

    static List<Entry> of(HunterAtlasTarget target, Actions actions) {
        List<Entry> entries = new ArrayList<>(specific(target, actions));
        if (actions.selectedPointCount() > 0) entries.add(new Entry(actions.forgetSelectedLabel(), actions::forgetSelected));
        if (actions.selectionCount() > 0) entries.add(new Entry("Follow selection (" + actions.selectionCount() + ")", actions::followSelection));
        if (actions.selectionCount() > 0) entries.add(new Entry(actions.crossFollowLabel(), actions::crossFollowSelection));
        entries.add(new Entry("Land, then turn the bot off", actions::land));
        entries.add(new Entry(actions.copyLabel(), () -> actions.copy(target)));
        return entries.stream().map(entry -> logged(target, entry)).toList();
    }

    private static List<Entry> specific(HunterAtlasTarget target, Actions actions) {
        return switch (target.kind()) {
            case MARK -> markEntries(target, actions);
            case BRANCH -> List.of(new Entry("Explore branch", () -> actions.explore(target.line())), new Entry("Go here and follow",
                () -> actions.goCell(target)), new Entry(actions.crossCellLabel(target), () -> actions.crossCell(target)), new Entry("Cancel order", actions::cancel));
            case EMPTY -> withCancel(actions, new Entry("Go here and follow", () -> actions.goCell(target)), new Entry(actions.crossCellLabel(target),
                () -> actions.crossCell(target)), new Entry("Center on me", actions::center), new Entry("Fit atlas", actions::fit),
                new Entry(actions.forgetVisibleLabel(), actions::forgetVisible), new Entry(actions.forgetExploredLabel(), actions::forgetExplored),
                new Entry("Dimensions: " + actions.dimensionsLabel(), actions::cycleDimensions));
        };
    }

    private static List<Entry> withCancel(Actions actions, Entry... entries) {
        List<Entry> all = new ArrayList<>(List.of(entries));
        if (actions.orderActive()) all.add(new Entry("Cancel order", actions::cancel));
        return all;
    }

    private static Entry logged(HunterAtlasTarget target, Entry entry) {
        return new Entry(entry.label(), () -> {
            HunterBuddyAddon.LOG.info("HunterBot MAP_MENU target=" + target.kind() + " entry=" + entry.label());
            entry.action().run();
        });
    }

    private static List<Entry> markEntries(HunterAtlasTarget target, Actions actions) {
        if (target.mark().id().startsWith(HunterAtlas.EXIT_PREFIX)) {
            return withCancel(actions, new Entry("Go here and follow", () -> actions.go(target.mark())), new Entry("Forget this point", () -> actions.forget(target.mark())));
        }
        if (crossable(target.mark().marker())) {
            return withCancel(actions, new Entry(actions.crossLabel(target.mark()), () -> actions.crossPortal(target.mark())));
        }
        return List.of();
    }

    private static boolean crossable(HunterAtlasData.Marker marker) {
        return marker == HunterAtlasData.Marker.PORTAL || marker == HunterAtlasData.Marker.USER_PORTAL || marker == HunterAtlasData.Marker.USED_PORTAL;
    }
}
