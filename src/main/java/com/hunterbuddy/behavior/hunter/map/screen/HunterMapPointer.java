package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

final class HunterMapPointer {
    record Host(Screen screen, Supplier<HunterMapPanels> panels, IntSupplier bottom, Targets targets) {}
    private static final int SELECT_PIXELS = 4;
    static final int RIGHT_BUTTON = 1;
    private static final int MIDDLE_BUTTON = 2;

    interface Targets {
        void select(MouseButtonEvent click);

        void selectArea(MouseButtonEvent click);

        void stopFollowing();
    }

    private final Screen screen;
    private final HunterMapViewport viewport;
    private final HunterMapAreaSelection area;
    private final Supplier<HunterMapPanels> panels;
    private final IntSupplier bottom;
    private final Targets targets;
    private final HunterMapPress state = new HunterMapPress();

    HunterMapPointer(Host host, HunterMapViewport viewport, HunterMapAreaSelection area) {
        screen = host.screen();
        this.viewport = viewport;
        this.area = area;
        panels = host.panels();
        bottom = host.bottom();
        targets = host.targets();
    }

    boolean inMapArea(MouseButtonEvent click) {
        return click.y() >= viewport.top() && click.y() < screen.height - bottom.getAsInt();
    }

    boolean begin(MouseButtonEvent click) {
        if (!pressesMap(click)) return false;
        state.begin(click.x(), click.y(), click.button());
        if (click.button() == RIGHT_BUTTON) area.begin(click.x(), click.y());
        return true;
    }

    boolean tracks(MouseButtonEvent click) { return state.tracks(click.button()); }

    void dragged(MouseButtonEvent click, double dx, double dy) {
        state.markMoved(click.x(), click.y(), SELECT_PIXELS);
        if (area.active()) {
            area.update(click.x(), click.y());
            return;
        }
        if (state.moved()) targets.stopFollowing();
        viewport.pan(dx, dy);
    }

    void released(MouseButtonEvent click) {
        state.release(() -> {
            try {
                if (area.active() && state.moved()) targets.selectArea(click);
                else if (state.clickedWith(click.button())) targets.select(click);
            } finally {
                area.end();
            }
        });
    }

    boolean scrolled(double x, double y, double vertical) {
        if (y < viewport.top() || y >= screen.height - bottom.getAsInt() || panels.get().contains(x, y)) return false;
        viewport.zoom(new HunterGroundPoint(x, y), vertical, new HunterMapViewport.Frame(screen.width, screen.height, bottom.getAsInt()));
        return true;
    }

    private boolean pressesMap(MouseButtonEvent click) {
        return (click.button() == 0 || click.button() == RIGHT_BUTTON || click.button() == MIDDLE_BUTTON) && inMapArea(click);
    }

}
