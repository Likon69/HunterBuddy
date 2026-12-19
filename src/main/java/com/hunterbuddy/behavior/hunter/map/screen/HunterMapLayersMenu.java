package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.menus.HunterMapMenu;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapPopup;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.MouseButtonEvent;

final class HunterMapLayersMenu implements HunterMapMenu {
    private final HunterMapLayers layers;
    private final HunterMapPopup popup = new HunterMapPopup("LAYERS", this::items);

    HunterMapLayersMenu(HunterMapLayers layers) { this.layers = layers; }

    private List<HunterMapPopup.Item> items() {
        List<HunterMapPopup.Item> items = new ArrayList<>();
        for (var layer : HunterMapLayers.Layer.values()) items.add(new HunterMapPopup.Item(
            layer.label, HunterMapButtonStyle.SECONDARY, () -> layers.toggle(layer),
            HunterMapLayers.shown(layer) ? HunterMapPopup.Box.CHECKED : HunterMapPopup.Box.EMPTY));
        return List.copyOf(items);
    }

    @Override public void open(Anchor anchor, Font text) { popup.open(anchor, text); }
    @Override public void draw(Display display) { popup.draw(display); }
    @Override public boolean click(MouseButtonEvent click, Font text) { return popup.click(click, text); }
}
