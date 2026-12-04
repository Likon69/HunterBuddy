package com.hunterbuddy.behavior.hunter.map.xaero;

interface HunterXaeroLink {
    record Saved(String viewedKey, boolean attachedCamera) {}

    String unavailable();

    Saved saved();

    Object show(Object origin, HunterXaeroTarget target, String viewedKey);

    boolean restore(Saved saved);

    Object current();

    void leave(Object origin);

    boolean childOf(Object screen, Object member);
}
