package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

public final class HunterMapFooterBar {
    public static final int HEIGHT = 32;
    private static final int MARGIN = 15;
    private static final int GAP = 28;
    private static final int CHEVRON_SPAN = HunterMapIcons.SIZE;
    private static final int LABEL = 0xffaebed3;
    private static final int WARN = HunterMapTheme.TEXT_WARM;
    private static final int PLAN = 0xff4ddbb9;
    private static final int HELP = 0xff91a2ba;

    public record Commands(BooleanSupplier orderActive, Runnable cancel, IntConsumer lava, Runnable help) {}

    private record Hit(int left, int right, Runnable action) {}

    private final Commands commands;
    private final List<Hit> hits = new ArrayList<>();

    public HunterMapFooterBar(Commands commands) { this.commands = commands; }

    public static String distance(HunterTally.Report session) { return String.format(Locale.ROOT, "%,d blocks travelled", session.distanceBlocks()); }

    public static String sessionLabel(HunterTally.Report session) { return session.started() ? "Session: " + session.minutes() + " min" : "No session"; }

    public void draw(DrawContext context, TextRenderer text, int width, int screenHeight, HunterTally.Report session, HunterAtlasPlan plan, String lava, HunterMapMouse mouse) {
        hits.clear();
        int top = screenHeight - HEIGHT, middle = top + HEIGHT / 2, textTop = middle - HunterMapFont.height(text) / 2 + 1;
        context.fill(0, top, width, screenHeight, HunterMapTheme.BAR);
        int x = MARGIN;
        HunterMapIcons.DOT.draw(context, x, middle, HunterMapTheme.STATE_RUNNING);
        x += 10;
        x = label(context, text, CoordinateCensor.apply(sessionLabel(session)), x, textTop, LABEL) + GAP;
        if (session.started()) x = label(context, text, distance(session), x, textTop, LABEL) + GAP;
        if (!plan.blocks().isEmpty()) x = label(context, text, "Planned: " + plan.plannedPercent() + "%", x, textTop, PLAN) + GAP;
        int lavaLeft = x;
        int lavaText = label(context, text, lava, x, textTop, hovered(mouse, x, HunterMapFont.width(text, lava) + CHEVRON_SPAN, top) ? HunterMapTheme.TEXT : LABEL);
        HunterMapIcons.CHEVRON.draw(context, lavaText + CHEVRON_SPAN / 2 + 1, middle + 1, LABEL);
        int lavaRight = lavaText + CHEVRON_SPAN;
        hits.add(new Hit(lavaLeft, lavaRight, () -> commands.lava().accept(lavaLeft)));
        int right = width - MARGIN;
        int helpWidth = HunterMapFont.width(text, "[?]");
        int helpLeft = right - helpWidth;
        label(context, text, "[?]", helpLeft, textTop, HELP);
        hits.add(new Hit(helpLeft, right, commands.help()));
        if (commands.orderActive().getAsBoolean()) {
            int cancelLeft = helpLeft - GAP - HunterMapFont.width(text, "Cancel order");
            label(context, text, "Cancel order", cancelLeft, textTop, WARN);
            hits.add(new Hit(cancelLeft, cancelLeft + HunterMapFont.width(text, "Cancel order"), commands.cancel()));
        }
    }

    private static boolean hovered(HunterMapMouse mouse, int left, int width, int barTop) { return mouse.x() >= left && mouse.x() < left + width && mouse.y() >= barTop; }

    private static int label(DrawContext context, TextRenderer text, String label, int x, int y, int color) {
        HunterMapFont.draw(context, text, label, x, y, color);
        return x + HunterMapFont.width(text, label);
    }

    public boolean click(Click click, int screenHeight) {
        if (click.button() != 0 || click.y() < screenHeight - HEIGHT) return false;
        for (Hit hit : hits) {
            if (click.x() >= hit.left() && click.x() < hit.right()) {
                hit.action().run();
                return true;
            }
        }
        return true;
    }
}
