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
        String crossPortalLabel(HunterAtlasData.Mark mark);
        String crossBranchLabel(HunterAtlasTarget target);
        String crossLookLabel(HunterAtlasTarget target);
        void crossLook(HunterAtlasTarget target);
        boolean inCorridor(HunterAtlasTarget target);
        boolean onTrailCell(HunterAtlasTarget target);
        void lookHere(HunterAtlasTarget target);
        void removeLook(HunterAtlasTarget target);
        void crossBranch(HunterAtlasTarget target);
        void crossPortal(HunterAtlasData.Mark mark);
        String forgetExploredLabel();
        void forgetExplored();
        String forgetVisibleLabel();
        void forgetVisible();
        int selectedPointCount();
        String forgetSelectedLabel();
        void forgetSelected();
        String copyLabel();
        void copy(HunterAtlasTarget target);
    }

    record Entry(String label, Runnable action) {}

    private HunterMapMenuEntries() {}

    static List<Entry> of(HunterAtlasTarget target, Actions actions, boolean editable) {
        if (!editable || target.kind() == HunterAtlasTarget.Kind.EMPTY) return List.of();
        List<Entry> entries = new ArrayList<>(orders(target, actions));
        if (target.kind() == HunterAtlasTarget.Kind.TRAIL_CELL || target.kind() == HunterAtlasTarget.Kind.BRANCH) entries.addAll(tools(actions));
        entries.add(new Entry(actions.copyLabel(), () -> actions.copy(target)));
        return entries.stream().map(entry -> logged(target, entry)).toList();
    }

    private static List<Entry> orders(HunterAtlasTarget target, Actions actions) {
        List<Entry> entries = new ArrayList<>();
        switch (target.kind()) {
            case MARK -> entries.addAll(markEntries(target, actions));
            case BRANCH, TRAIL_CELL -> {
                if (target.kind() == HunterAtlasTarget.Kind.BRANCH) {
                    entries.add(new Entry("Follow this trail", () -> actions.explore(target.line())));
                    entries.add(new Entry(actions.crossBranchLabel(target), () -> actions.crossBranch(target)));
                }
                if (target.kind() == HunterAtlasTarget.Kind.TRAIL_CELL || actions.onTrailCell(target)) {
                    entries.add(new Entry("Fly here", () -> actions.goCell(target)));
                    entries.add(new Entry(actions.crossLookLabel(target), () -> actions.crossLook(target)));
                }
                if (actions.inCorridor(target)) entries.add(new Entry("Look here too", () -> actions.lookHere(target)));
            }
            case LOOK_POINT -> entries.add(new Entry("Remove this point", () -> actions.removeLook(target)));
            case EMPTY -> {}
        }
        return entries;
    }

    private static List<Entry> tools(Actions actions) {
        List<Entry> entries = new ArrayList<>(List.of(new Entry(actions.forgetVisibleLabel(), actions::forgetVisible),
            new Entry(actions.forgetExploredLabel(), actions::forgetExplored)));
        if (actions.selectedPointCount() > 0) entries.add(new Entry(actions.forgetSelectedLabel(), actions::forgetSelected));
        return entries;
    }

    private static Entry logged(HunterAtlasTarget target, Entry entry) {
        return new Entry(entry.label(), () -> {
            HunterBuddyAddon.LOG.info("HunterBot MAP_MENU target=" + target.kind() + " entry=" + entry.label());
            entry.action().run();
        });
    }

    private static List<Entry> markEntries(HunterAtlasTarget target, Actions actions) {
        if (target.mark().id().startsWith(HunterAtlas.EXIT_PREFIX)) {
            return List.of(new Entry("Follow from this exit", () -> actions.go(target.mark())), new Entry("Forget this point", () -> actions.forget(target.mark())));
        }
        if (crossable(target.mark().marker())) {
            return List.of(new Entry(actions.crossPortalLabel(target.mark()), () -> actions.crossPortal(target.mark())));
        }
        return List.of();
    }

    private static boolean crossable(HunterAtlasData.Marker marker) {
        return marker == HunterAtlasData.Marker.PORTAL || marker == HunterAtlasData.Marker.USER_PORTAL || marker == HunterAtlasData.Marker.USED_PORTAL;
    }
}
