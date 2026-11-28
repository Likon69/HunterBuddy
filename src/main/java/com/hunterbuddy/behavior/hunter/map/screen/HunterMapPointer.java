package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.Screen;

final class HunterMapPointer {
    record Host(Screen screen, Supplier<HunterMapPanels> panels, IntSupplier bottom, Targets targets) {}
    private static final int SELECT_PIXELS = 4;
    static final int RIGHT_BUTTON = 1;
    private static final int MIDDLE_BUTTON = 2;

    interface Targets {
        void select(Click click);

        void selectArea(Click click);

        void stopFollowing();
    }

    private final Screen screen;
    private final HunterMapViewport viewport;
    private final HunterMapAreaSelection area;
    private final Supplier<HunterMapPanels> panels;
    private final IntSupplier bottom;
    private final Targets targets;
    private HunterGroundPoint drag;
    private HunterGroundPoint press;
    private boolean moved;
    private int dragButton;

    HunterMapPointer(Host host, HunterMapViewport viewport, HunterMapAreaSelection area) {
        screen = host.screen();
        this.viewport = viewport;
        this.area = area;
        panels = host.panels();
        bottom = host.bottom();
        targets = host.targets();
    }

    boolean inMapArea(Click click) {
        return click.y() >= viewport.top() && click.y() < screen.height - bottom.getAsInt();
    }

    boolean begin(Click click) {
        if (!pressesMap(click)) return false;
        drag = new HunterGroundPoint(click.x(), click.y());
        press = drag;
        dragButton = click.button();
        moved = false;
        if (click.button() == RIGHT_BUTTON) area.begin(click.x(), click.y());
        return true;
    }

    boolean tracks(Click click) { return drag != null && click.button() == dragButton; }

    void dragged(Click click, double dx, double dy) {
        moved |= pressDistance(click) >= SELECT_PIXELS;
        if (area.active()) {
            area.update(click.x(), click.y());
            return;
        }
        if (moved) targets.stopFollowing();
        viewport.pan(dx, dy);
    }

    void released(Click click) {
        if (area.active() && moved) targets.selectArea(click);
        else if (clicked(click)) targets.select(click);
        area.end();
        press = null;
        moved = false;
        drag = null;
    }

    boolean scrolled(double x, double y, double vertical) {
        if (y < viewport.top() || y >= screen.height - bottom.getAsInt() || panels.get().contains(x, y)) return false;
        viewport.zoom(new HunterGroundPoint(x, y), vertical, new HunterMapViewport.Frame(screen.width, screen.height, bottom.getAsInt()));
        return true;
    }

    private boolean pressesMap(Click click) {
        return (click.button() == 0 || click.button() == RIGHT_BUTTON || click.button() == MIDDLE_BUTTON) && inMapArea(click);
    }

    private double pressDistance(Click click) {
        return press == null ? 0 : Math.hypot(click.x() - press.x(), click.y() - press.z());
    }

    private boolean clicked(Click click) { return press != null && !moved && click.button() == 0; }

}
