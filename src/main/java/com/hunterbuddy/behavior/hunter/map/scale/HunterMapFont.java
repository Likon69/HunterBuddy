package com.hunterbuddy.behavior.hunter.map.scale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class HunterMapFont {
    private HunterMapFont() {}

    public static double factor() { return factor(1); }

    public static final int BASE_HEIGHT = 9;

    public static double factor(double relative) {
        double screen = HunterMapUiScale.chosen();
        double physical = HunterFontGrid.physical(screen);
        return (relative == 1 ? physical : HunterFontGrid.fitting(physical * relative)) / screen;
    }

    public static double effective(double relative) { return relative == 1 ? 1 : factor(relative) / factor(); }

    public static int extra(Font font) { return height(font) - BASE_HEIGHT; }

    public static int width(Font font, String text) { return (int) Math.ceil(font.width(text) * factor()); }

    public static int width(Font font, Component text) { return (int) Math.ceil(font.width(text) * factor()); }

    public static int height(Font font) { return (int) Math.ceil(font.lineHeight * factor()); }

    public static String trim(Font font, String text, int width) { return font.plainSubstrByWidth(text, (int) Math.floor(width / factor())); }

    public static void draw(GuiGraphicsExtractor context, Font font, String text, int x, int y, int color) { draw(context, font, text, x, y, color, 1); }

    public static void draw(GuiGraphicsExtractor context, Font font, String text, int x, int y, int color, double relative) {
        place(context, x, y, factor(relative), () -> context.text(font, text, 0, 0, color, true));
    }

    public static void draw(GuiGraphicsExtractor context, Font font, Component text, int x, int y, int color) {
        place(context, x, y, factor(1), () -> context.text(font, text, 0, 0, color, true));
    }

    private static void place(GuiGraphicsExtractor context, int x, int y, double factor, Runnable drawing) {
        double screen = HunterMapUiScale.chosen();
        float scale = (float) factor;
        var matrices = context.pose();
        matrices.pushMatrix();
        matrices.translate((float) (Math.round(x * screen) / screen), (float) (Math.round(y * screen) / screen));
        matrices.scale(scale, scale);
        drawing.run();
        matrices.popMatrix();
    }
}
