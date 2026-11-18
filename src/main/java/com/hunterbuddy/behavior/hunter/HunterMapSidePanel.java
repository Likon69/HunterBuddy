package com.hunterbuddy.behavior.hunter;

import java.util.List;

interface HunterMapSidePanel {
    String title();

    String icon();

    boolean visible();

    List<HunterMapPanelRow> rows();
}
