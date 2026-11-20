package com.hunterbuddy.behavior.hunter.map.panels;

import java.util.List;

interface HunterMapSidePanel {
    String title();

    String icon();

    boolean visible();

    List<HunterMapPanelRow> rows();
}
