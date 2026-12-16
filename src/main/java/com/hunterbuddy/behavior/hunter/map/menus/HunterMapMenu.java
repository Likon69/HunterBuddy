package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import net.minecraft.client.font.TextRenderer;
import com.hunterbuddy.gui.input.Click;
import net.minecraft.client.gui.DrawContext;

public interface HunterMapMenu {
    record Anchor(int left, int top, int width) {}
    record Display(DrawContext context, TextRenderer text, int width, int height, HunterMapMouse mouse) {}

    void open(Anchor anchor, TextRenderer text);
    void draw(Display display);
    boolean click(Click click, TextRenderer text);
    default void scroll(double vertical) {}
}
