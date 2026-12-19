package com.hunterbuddy.modules.waypointfollow;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

public final class XaeroMapFocus {
    private static final String MAP_SCREEN_CLASS = "xaero.map.gui.GuiMap";
    private static final String TEXT_FIELD_MARK = "TextField";

    private XaeroMapFocus() {
    }

    public static boolean textFieldFocused() {
        Screen screen = MeteorClient.mc.gui.screen();
        if (screen == null || !MAP_SCREEN_CLASS.equals(screen.getClass().getName())) return false;
        GuiEventListener focused = screen.getFocused();
        return focused instanceof EditBox
            || (focused != null && focused.getClass().getName().contains(TEXT_FIELD_MARK));
    }
}
