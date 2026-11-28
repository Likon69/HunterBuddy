package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.screen.HunterMapActionEntries;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class HunterMapDataEntries {
    private HunterMapDataEntries() {}

    public static List<HunterMapPopup.Item> of(HunterMapActionEntries.Actions actions, BooleanSupplier editable) {
        if (!editable.getAsBoolean()) return List.of(new HunterMapPopup.Item("READ ONLY - view the bot dimension", HunterMapButtonStyle.DISABLED, null));
        var visible = new HunterMapPopup.Item(actions.forgetVisibleLabel(), HunterMapButtonStyle.DESTRUCTIVE, () -> run(editable, actions::forgetVisible));
        var explored = actions.forgetExploredAvailable()
            ? new HunterMapPopup.Item(actions.forgetExploredLabel(), HunterMapButtonStyle.DESTRUCTIVE, () -> run(editable, actions::forgetExplored))
            : new HunterMapPopup.Item(actions.forgetExploredLabel(), HunterMapButtonStyle.DISABLED, null);
        return List.of(visible, explored, new HunterMapPopup.Item("Second click confirms deletion", HunterMapButtonStyle.DISABLED, null), new HunterMapPopup.Item("Portals and attempts are protected", HunterMapButtonStyle.DISABLED, null));
    }

    private static void run(BooleanSupplier editable, Runnable action) { if (editable.getAsBoolean()) action.run(); }
}
