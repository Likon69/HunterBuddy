package com.hunterbuddy.behavior.hunter.map.panels;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

final class HunterMapPanelContents {
    record Snapshot(String title, String icon, List<HunterMapPanelRow> rows, long sampled, int stripe, HunterMapSidePanel.Look look, boolean closable, boolean addable) {
    }
    private static final long REFRESH_NANOS = 200_000_000L;
    private final BooleanSupplier privacy;
    private boolean censored;
    private final Map<HunterMapSidePanel, Snapshot> snapshots = new IdentityHashMap<>();

    HunterMapPanelContents(BooleanSupplier privacy) { this.privacy = privacy; }

    Snapshot read(HunterMapSidePanel panel, long now) {
        boolean nextCensored = privacy.getAsBoolean();
        if (nextCensored != censored) { invalidate(); censored = nextCensored; }
        Snapshot known = snapshots.get(panel);
        if (known != null && now - known.sampled() < REFRESH_NANOS) return known;
        List<HunterMapPanelRow> rows = List.copyOf(panel.rows());
        Snapshot next = new Snapshot(panel.title(), panel.icon(), rows, now, panel.stripe(), panel.look(), panel.close() != null, panel.add() != null);
        snapshots.put(panel, next);
        return next;
    }

    void invalidate() { snapshots.clear(); }
}
