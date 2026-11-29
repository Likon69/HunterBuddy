package com.hunterbuddy.behavior.hunter.map.scale;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

public final class HunterMapFont {
    private HunterMapFont() {}

    public static double factor() { return factor(1); }

    public static final int BASE_HEIGHT = 9;

    public static double factor(double relative) {
        double screen = HunterMapUiScale.chosen();
        double physical = HunterFontGrid.physical(screen);
        return (relative == 1 ? physical : HunterFontGrid.fitting(physical * relative)) / screen;
    }

    public static double factorAtLeast(double relative) {
        double screen = HunterMapUiScale.chosen();
        return HunterFontGrid.atLeast(screen * relative) / screen;
    }

    public static double effective(double relative) { return relative == 1 ? 1 : factor(relative) / factor(); }

    public static double effectiveAtLeast(double relative) { return factorAtLeast(relative) / factor(); }

    public static int extra(TextRenderer font) { return height(font) - BASE_HEIGHT; }

    public static int width(TextRenderer font, String text) { return (int) Math.ceil(font.getWidth(text) * factor()); }

    public static int width(TextRenderer font, Text text) { return (int) Math.ceil(font.getWidth(text) * factor()); }

    public static int height(TextRenderer font) { return (int) Math.ceil(font.fontHeight * factor()); }

    public static String trim(TextRenderer font, String text, int width) { return font.trimToWidth(text, (int) Math.floor(width / factor())); }

    public static void draw(DrawContext context, TextRenderer font, String text, int x, int y, int color) { draw(context, font, text, x, y, color, 1); }

    public static void draw(DrawContext context, TextRenderer font, String text, int x, int y, int color, double relative) {
        place(context, x, y, factor(relative), () -> context.drawText(font, text, 0, 0, color, true));
    }

    public static void drawAtLeast(DrawContext context, TextRenderer font, String text, int x, int y, int color, double relative) {
        place(context, x, y, factorAtLeast(relative), () -> context.drawText(font, text, 0, 0, color, true));
    }

    public static void draw(DrawContext context, TextRenderer font, Text text, int x, int y, int color) {
        place(context, x, y, factor(1), () -> context.drawText(font, text, 0, 0, color, true));
    }

    private static void place(DrawContext context, int x, int y, double factor, Runnable drawing) {
        double screen = HunterMapUiScale.chosen();
        float scale = (float) factor;
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((float) (Math.round(x * screen) / screen), (float) (Math.round(y * screen) / screen));
        matrices.scale(scale, scale);
        drawing.run();
        matrices.popMatrix();
    }
}
