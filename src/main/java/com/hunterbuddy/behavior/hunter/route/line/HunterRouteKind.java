package com.hunterbuddy.behavior.hunter.route.line;

import java.util.ArrayList;
import java.util.List;

public enum HunterRouteKind {
    TRUNK, FORTH, BACK, LOOP, REFLOWN, SHORTCUT, VISIT, VISIT_RETURN;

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
        for (int at = 0; at < n; at++) out.add(kinds.get(at == 0 ? n - 1 : n - at).reversed());
        return out;
    }
}
