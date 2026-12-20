package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

public final class HunterMapFooterBar {
    public static final int HEIGHT = 32;
    private static final int DOCK_WIDTH = 120;
    private static final int CHEVRON_SPAN = HunterMapIcons.SIZE;
    private static final int LABEL = 0xffaebed3;
    private static final int WARN = HunterMapTheme.TEXT_WARM;
    private static final int PLAN = 0xff4ddbb9;
    private static final int HELP = 0xff91a2ba;

    public record Commands(BooleanSupplier orderActive, Runnable cancel, IntConsumer lava, Runnable help) {}

    private final Commands commands;
    private List<HunterFooterLayout.Slot> slots = List.of();

    public HunterMapFooterBar(Commands commands) { this.commands = commands; }

    public static String distance(HunterTally.Report session) { return String.format(Locale.ROOT, "%,d blocks travelled", session.distanceBlocks()); }

    public static String sessionLabel(HunterTally.Report session) { return session.started() ? "Session: " + session.minutes() + " min" : "No session"; }

    private static String values(String label) {
        return java.util.Arrays.stream(label.split("\\|")).map(part -> part.substring(part.indexOf(':') + 1).trim()).collect(java.util.stream.Collectors.joining(" | "));
    }

    public void draw(GuiGraphicsExtractor context, Font text, int width, int screenHeight, HunterTally.Report session, HunterAtlasPlan plan, String lava, HunterMapMouse mouse, int dockWidth) {
        int top = screenHeight - HEIGHT, middle = top + HEIGHT / 2, textTop = middle - HunterMapFont.height(text) / 2 + 1;
        context.fill(0, top, width, screenHeight, HunterMapTheme.BAR);
        HunterMapIcons.DOT.draw(context, HunterFooterLayout.MARGIN, middle, HunterMapTheme.STATE_RUNNING);
        Map<HunterFooterLayout.Kind, List<String>> forms = new EnumMap<>(HunterFooterLayout.Kind.class);
        forms.put(HunterFooterLayout.Kind.SESSION, List.of(CoordinateCensor.apply(sessionLabel(session)), session.started() ? session.minutes() + " min" : "-"));
        if (session.started()) forms.put(HunterFooterLayout.Kind.DISTANCE, List.of(distance(session), String.format(Locale.ROOT, "%,d blocks", session.distanceBlocks()), String.format(Locale.ROOT, "%,d", session.distanceBlocks())));
        if (!plan.blocks().isEmpty()) forms.put(HunterFooterLayout.Kind.PLANNED, List.of("Planned: " + plan.plannedPercent() + "%", plan.plannedPercent() + "%"));
        forms.put(HunterFooterLayout.Kind.LAVA, List.of(lava, values(lava)));
        slots = HunterFooterLayout.of(new HunterFooterLayout.Input(width, dockWidth, commands.orderActive().getAsBoolean(), forms, string -> HunterMapFont.width(text, string), CHEVRON_SPAN));
        for (HunterFooterLayout.Slot slot : slots) {
            boolean lavaSlot = slot.kind() == HunterFooterLayout.Kind.LAVA;
            int color = switch (slot.kind()) {
                case PLANNED -> PLAN;
                case CANCEL -> WARN;
                case HELP -> HELP;
                case LAVA -> hovered(mouse, slot, top) ? HunterMapTheme.TEXT : LABEL;
                default -> LABEL;
            };
            HunterMapFont.draw(context, text, slot.text(), slot.left(), textTop, color);
            if (lavaSlot) HunterMapIcons.CHEVRON.draw(context, slot.right() - CHEVRON_SPAN / 2 + 1, middle + 1, LABEL);
        }
    }

    public HunterScreenBox dock(int screenHeight, int height) {
        int top = screenHeight - HEIGHT + (HEIGHT - height) / 2;
        return new HunterScreenBox(HunterFooterLayout.MARGIN + HunterFooterLayout.DOT_SPAN, top, HunterFooterLayout.MARGIN + HunterFooterLayout.DOT_SPAN + DOCK_WIDTH, top + height);
    }

    private static boolean hovered(HunterMapMouse mouse, HunterFooterLayout.Slot slot, int barTop) { return mouse.x() >= slot.left() && mouse.x() < slot.right() && mouse.y() >= barTop; }

    public boolean click(MouseButtonEvent click, int screenHeight) {
        if (click.button() != InputConstants.MOUSE_BUTTON_LEFT || click.y() < screenHeight - HEIGHT) return false;
        for (HunterFooterLayout.Slot slot : slots) {
            if (click.x() < slot.left() || click.x() >= slot.right()) continue;
            switch (slot.kind()) {
                case LAVA -> commands.lava().accept(slot.left());
                case CANCEL -> commands.cancel().run();
                case HELP -> commands.help().run();
                default -> { return true; }
            }
            return true;
        }
        return true;
    }
}
