package com.hunterbuddy.behavior.hunter.route.line;

import java.util.ArrayList;
import java.util.List;

public enum HunterRouteKind {
    TRUNK, FORTH, BACK, LOOP, REFLOWN, SHORTCUT, VISIT, VISIT_ENTRY, VISIT_RETURN, BYPASSED;

    public boolean point() { return this == VISIT || this == VISIT_ENTRY || this == VISIT_RETURN || this == BYPASSED; }

    private HunterRouteKind flipped() {
        return switch (this) {
            case VISIT_ENTRY -> VISIT_RETURN;
            case VISIT_RETURN -> VISIT_ENTRY;
            default -> this;
        };
    }

    public boolean bound() { return this == VISIT_ENTRY || this == VISIT_RETURN; }

    public HunterRouteKind reversed() {
        return switch (this) {
            case FORTH -> BACK;
            case BACK -> FORTH;
            default -> this;
        };
    }

    public static List<HunterRouteKind> reversedPath(List<HunterRouteKind> kinds) {
        int n = kinds.size();
        List<HunterRouteKind> out = new ArrayList<>(n);
        for (int at = 0; at < n; at++) {
            HunterRouteKind own = kinds.get(n - 1 - at);
            HunterRouteKind arriving = kinds.get(at == 0 ? n - 1 : n - at);
            out.add(own.point() ? own.flipped() : arriving.point() ? TRUNK : arriving.reversed());
        }
        return out;
    }
}
