package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapSessionText;
import java.util.ArrayList;
import java.util.List;

final class HunterMapFooterContent {
    private static final String HINT = "Click select | Drag pan | Wheel zoom | ? Help";

    private HunterMapFooterContent() {}

    static List<String> lines(HunterTally.Report session, HunterAtlasPlan plan, String selected, String order) {
        List<String> lines = new ArrayList<>();
        lines.add(HunterMapSessionText.details(session));
        if (!selected.isEmpty()) lines.add(selected);
        if (!plan.blocks().isEmpty()) lines.add(plan.coverageLabel());
        if (!order.isBlank()) lines.add(order);
        lines.add(HINT);
        return lines.stream().map(CoordinateCensor::apply).toList();
    }
}
