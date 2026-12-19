package com.hunterbuddy.behavior.hunter.map.menus;

import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

public interface HunterMapMenu {
    record Anchor(int left, int top, int width) {}
    record Display(GuiGraphics context, Font text, int width, int height, HunterMapMouse mouse) {}

    void open(Anchor anchor, Font text);
    void draw(Display display);
    boolean click(MouseButtonEvent click, Font text);
    default void scroll(double vertical) {}
}
