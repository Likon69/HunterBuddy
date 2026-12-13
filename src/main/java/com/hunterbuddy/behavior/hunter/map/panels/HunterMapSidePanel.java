package com.hunterbuddy.behavior.hunter.map.panels;

import java.util.List;

interface HunterMapSidePanel {
    String title();

    String icon();

    boolean visible();

    List<HunterMapPanelRow> rows();

    enum Look { CAPTION, HEADLINE, ROW }

    default int stripe() { return 0; }
    default boolean initiallyExpanded() { return true; }

    default Look look() { return Look.CAPTION; }

    default Runnable close() { return null; }

    default Runnable add() { return null; }
}
