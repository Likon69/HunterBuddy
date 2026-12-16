package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapTool;
import java.util.EnumMap;
import net.minecraft.client.font.TextRenderer;
import com.hunterbuddy.gui.input.Click;

public final class HunterMapMenus {
    public enum Kind {
        DIMENSION(HunterMapTool.DIMENSION), LAYERS(HunterMapTool.LAYERS), DATA(HunterMapTool.DATA), HELP(HunterMapTool.HELP), LAVA_FLOW(HunterMapTool.LAVA_FLOW);
        private final HunterMapTool tool;
        Kind(HunterMapTool tool) { this.tool = tool; }
        public HunterMapTool tool() { return tool; }
    }

    private final EnumMap<Kind, HunterMapMenu> menus = new EnumMap<>(Kind.class);
    private final Runnable closed;
    private Kind opened;

    public HunterMapMenus(Runnable closed) { this.closed = closed; }

    public void register(Kind kind, HunterMapMenu menu) { menus.put(kind, menu); }

    public boolean isOpen() { return opened != null; }
    public boolean isOpen(Kind kind) { return opened == kind; }

    public void close() {
        if (opened == null) return;
        opened = null;
        closed.run();
    }

    public void toggle(Kind kind, HunterMapMenu.Anchor anchor, TextRenderer text) {
        Kind previous = opened;
        close();
        if (previous == kind) return;
        opened = kind;
        menus.get(kind).open(anchor, text);
    }

    public void beforeControl(HunterMapTool tool) { if (opened != null && opened.tool() != tool) close(); }

    public void draw(HunterMapMenu.Display display) { if (opened != null) menus.get(opened).draw(display); }

    public boolean click(Click click, TextRenderer text) {
        if (opened == null) return false;
        boolean inside = menus.get(opened).click(click, text);
        if (!inside) close();
        return true;
    }

    public boolean scroll(double vertical) {
        if (opened == null) return false;
        menus.get(opened).scroll(vertical);
        return true;
    }
}
