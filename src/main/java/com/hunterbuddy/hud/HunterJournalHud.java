package com.hunterbuddy.hud;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.HunterInfoRow;
import com.hunterbuddy.behavior.hunter.HunterJournal;
import com.hunterbuddy.behavior.hunter.HunterJournalEntry;
import com.hunterbuddy.behavior.hunter.HunterJournalTab;
import com.hunterbuddy.modules.TreeJava;
import com.hunterbuddy.modules.messenger.ui.Painter;
import com.hunterbuddy.modules.messenger.ui.Pointer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.client.gui.screen.ChatScreen;

public class HunterJournalHud extends HudElement {
    public static final HudElementInfo<HunterJournalHud> INFO = new HudElementInfo<>(
        HunterBuddyAddon.HUD_GROUP, "HunterBotJournal",
        "Tabbed HunterBot window: an Info page with the bot state and per-topic event journals. Always drawn while HunterBot runs; tabs and scrolling work while the chat is open.",
        HunterJournalHud::new);

    static {
        MeteorClient.EVENT_BUS.subscribe(HunterJournalInput.class);
    }

    private static final long DRAWN_WINDOW_MS = 250L;
    private static final double SCROLLBAR = 6.0;
    private static final double COLUMN_GAP = 16.0;
    private static final double COLUMN_MIN_WIDTH = 520.0;
    private static final int RESERVED_EVENT_ROWS = 4;
    private static final Color GOOD = new Color(110, 220, 130);
    private static final Color WARN = new Color(255, 190, 70);
    private static final Color BAD = new Color(255, 100, 100);
    private static final List<HunterInfoRow> WAITING = List.of(HunterInfoRow.heading("Status"),
        HunterInfoRow.plain("State", "waiting for the first update"));

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgColors = settings.createGroup("Colors");

    private final Setting<HunterJournalTab> activeTab = sgGeneral.add(new EnumSetting.Builder<HunterJournalTab>()
        .name("active-tab").description("Tab shown in the window. Clicking a tab while the chat is open changes it.")
        .defaultValue(HunterJournalTab.INFO).build());

    private final Setting<Integer> width = sgGeneral.add(new IntSetting.Builder()
        .name("width").description("Window width in pixels.")
        .defaultValue(820).min(560).max(2400).sliderRange(600, 1400).build());

    private final Setting<Integer> height = sgGeneral.add(new IntSetting.Builder()
        .name("height").description("Window height in pixels.")
        .defaultValue(540).min(160).max(1600).sliderRange(240, 1000).build());

    private final Setting<Double> textScale = sgGeneral.add(new DoubleSetting.Builder()
        .name("text-scale").description("Scale of the window text.")
        .defaultValue(0.85).min(0.4).max(3.0).sliderRange(0.5, 1.5).build());

    private final Setting<Boolean> textShadow = sgGeneral.add(new BoolSetting.Builder()
        .name("text-shadow").description("Render shadow behind text.").defaultValue(true).build());

    private final Setting<Integer> scrollStep = sgGeneral.add(new IntSetting.Builder()
        .name("scroll-step").description("Lines moved by one mouse wheel notch.")
        .defaultValue(3).min(1).max(20).sliderRange(1, 10).build());

    private final Setting<Double> cornerRadius = sgGeneral.add(new DoubleSetting.Builder()
        .name("corner-radius").description("Roundness of the window, in pixels.")
        .defaultValue(8.0).min(0.0).max(16.0).sliderRange(0.0, 12.0).build());

    private final Setting<SettingColor> backgroundColor = sgColors.add(new ColorSetting.Builder()
        .name("background-color").description("Window background. The alpha is the transparency.")
        .defaultValue(new SettingColor(18, 22, 30, 150)).build());

    private final Setting<SettingColor> headerColor = sgColors.add(new ColorSetting.Builder()
        .name("header-color").description("Tab bar background.")
        .defaultValue(new SettingColor(30, 38, 52, 170)).build());

    private final Setting<SettingColor> textColor = sgColors.add(new ColorSetting.Builder()
        .name("text-color").description("Main text.")
        .defaultValue(new SettingColor(235, 240, 248, 255)).build());

    private final Setting<SettingColor> dimColor = sgColors.add(new ColorSetting.Builder()
        .name("dim-color").description("Labels, times and inactive tabs.")
        .defaultValue(new SettingColor(140, 152, 170, 255)).build());

    private final Setting<SettingColor> accentColor = sgColors.add(new ColorSetting.Builder()
        .name("accent-color").description("Section headings and scroll indicator.")
        .defaultValue(new SettingColor(255, 170, 60, 255)).build());

    private final HunterJournalTab[] tabs = HunterJournalTab.values();
    private final double[] labelWidth = new double[tabs.length];
    private final double[] tabX = new double[tabs.length];
    private final double[] tabW = new double[tabs.length];
    private final int[] scrollBack = new int[tabs.length];
    private final long[] seen = new long[tabs.length];
    private final List<HunterJournalEntry> window = new ArrayList<>();
    private final UnaryOperator<String> lineFitter = this::fitLine;
    private final double[] labelColumn = new double[2];
    private Painter painter;
    private double measuredScale = Double.NaN;
    private double measuredWidth = Double.NaN;
    private boolean measuredShadow;
    private boolean censoredCoords;
    private int generation;
    private double lineH;
    private double rowH;
    private double pad;
    private double headerH;
    private double timeWidth;
    private double lineWidth;
    private double tabTop;
    private double tabHeight;
    private int visibleRows;
    private long drawnAt;
    private List<HunterInfoRow> laidOut = List.of();
    private int laidOutGeneration = -1;
    private int columns;
    private int split;
    private double columnWidth;
    private String[] shown = new String[0];

    public HunterJournalHud() {
        super(INFO);
    }

    public static void show() {
        Hud hud = Hud.get();
        if (hud == null) return;
        for (HudElement element : hud) if (element instanceof HunterJournalHud) return;
        hud.add(INFO, 10, 10);
    }

    static HunterJournalHud find() {
        Hud hud = Hud.get();
        if (hud == null || !hud.active) return null;

        for (HudElement element : hud) {
            if (element instanceof HunterJournalHud journal && journal.isDrawn()) return journal;
        }
        return null;
    }

    private boolean isDrawn() {
        return isActive() && System.currentTimeMillis() - drawnAt < DRAWN_WINDOW_MS;
    }

    boolean contains(double px, double py) {
        return px >= x && px < x + width.get() && py >= y && py < y + height.get();
    }

    void click(double px, double py) {
        if (py < tabTop || py >= tabTop + tabHeight) return;
        for (int i = 0; i < tabs.length; i++) {
            if (px >= tabX[i] && px < tabX[i] + tabW[i]) {
                activeTab.set(tabs[i]);
                return;
            }
        }
    }

    void scroll(double wheel) {
        HunterJournalTab tab = activeTab.get();
        int index = tab.ordinal();
        int max = Math.max(0, HunterJournal.get().size(tab) - visibleRows);
        scrollBack[index] = Math.max(0, Math.min(max, scrollBack[index] + (wheel > 0 ? scrollStep.get() : -scrollStep.get())));
    }

    @Override
    public void onFontChanged() {
        measuredScale = Double.NaN;
    }

    @Override
    public void render(HudRenderer renderer) {
        HunterJournal journal = HunterJournal.get();
        if (!journal.running() && !isInEditor()) {
            setSize(0.0, 0.0);
            return;
        }

        TreeJava module = Modules.get().get(TreeJava.class);
        boolean censor = module != null && module.censorCoordsEnabled();
        if (censor != censoredCoords) {
            censoredCoords = censor;
            generation++;
        }

        double w = width.get();
        double h = height.get();
        setSize(w, h);
        drawnAt = System.currentTimeMillis();
        painter = new Painter(renderer, textScale.get(), textShadow.get());
        measure(w);

        boolean interactive = MeteorClient.mc.currentScreen instanceof ChatScreen;
        double px = interactive ? Pointer.x() : -1.0;
        double py = interactive ? Pointer.y() : -1.0;

        double radius = cornerRadius.get();
        painter.round(x, y, w, h, radius, backgroundColor.get());
        painter.round(x, y, w, headerH, radius, headerColor.get(), true, false);
        painter.rect(x + radius, y + headerH - 1.0, w - radius * 2.0, 1.0, painter.with(accentColor.get(), 75));
        drawTabs(w, px, py);

        double ax = x + pad;
        double ay = y + headerH + pad / 2.0 + 1.0;
        double aw = w - pad * 2.0;
        double ah = y + h - pad - ay;
        HunterJournalTab tab = activeTab.get();
        if (tab == HunterJournalTab.INFO) drawInfo(journal, ax, ay, aw, ah);
        else drawEvents(journal, tab, ax, ay, aw, ah);
    }

    private void measure(double w) {
        double scale = textScale.get();
        boolean shadow = textShadow.get();
        if (scale == measuredScale && w == measuredWidth && shadow == measuredShadow) return;

        measuredScale = scale;
        measuredWidth = w;
        measuredShadow = shadow;
        lineH = painter.lineHeight();
        rowH = lineH + 2.0;
        pad = Math.max(4.0, Math.round(lineH * 0.5));
        headerH = lineH + pad * 2.0;
        timeWidth = painter.width("00:00:00") + 8.0;
        lineWidth = w - pad * 2.0 - SCROLLBAR - timeWidth;
        for (int i = 0; i < tabs.length; i++) labelWidth[i] = painter.width(tabs[i].label());
        generation++;
    }

    private void drawTabs(double w, double px, double py) {
        double gap = 2.0;
        double total = 0.0;
        for (double label : labelWidth) total += label;
        double padX = Math.max(3.0, Math.min(10.0, (w - pad * 2.0 - gap * (tabs.length - 1) - total) / (2.0 * tabs.length)));
        tabTop = y + 2.0;
        tabHeight = headerH - 3.0;

        double cursor = x + pad;
        for (int i = 0; i < tabs.length; i++) {
            tabX[i] = cursor;
            tabW[i] = labelWidth[i] + padX * 2.0;
            cursor += tabW[i] + gap;

            Color color = tabs[i].color();
            boolean active = tabs[i] == activeTab.get();
            boolean hover = px >= tabX[i] && px < tabX[i] + tabW[i] && py >= tabTop && py < tabTop + tabHeight;
            if (active) {
                painter.round(tabX[i], tabTop, tabW[i], tabHeight, 4.0, painter.with(color, 55), true, false);
                painter.rect(tabX[i], tabTop + tabHeight - 2.0, tabW[i], 2.0, color);
            } else if (hover) {
                painter.rect(tabX[i], tabTop, tabW[i], tabHeight, painter.with(color, 35));
            }
            painter.text(tabs[i].label(), tabX[i] + padX, tabTop + (tabHeight - lineH) / 2.0, active || hover ? color : dimColor.get());
        }
    }

    private void drawInfo(HunterJournal journal, double ax, double ay, double aw, double ah) {
        List<HunterInfoRow> rows = journal.info();
        if (rows.isEmpty()) rows = WAITING;
        if (rows != laidOut || laidOutGeneration != generation) layout(rows, aw);

        int tallest = columns == 1 ? rows.size() : Math.max(split, rows.size() - split);
        int stateRows = Math.min(tallest, Math.max(0, (int) (ah / rowH) - RESERVED_EVENT_ROWS));
        for (int c = 0; c < columns; c++) {
            int from = c == 0 ? 0 : split;
            int to = c == 0 ? split : rows.size();
            double cx = ax + c * (columnWidth + COLUMN_GAP);
            for (int i = from; i < to && i - from < stateRows; i++) {
                HunterInfoRow row = rows.get(i);
                double ry = ay + (i - from) * rowH;
                if (row.heading()) {
                    painter.text(row.label(), cx, ry, accentColor.get());
                } else {
                    painter.text(row.label(), cx, ry, dimColor.get());
                    painter.text(shown[i], cx + labelColumn[c], ry, levelColor(row.level()));
                }
            }
        }

        double separator = ay + stateRows * rowH + 2.0;
        painter.rect(ax, separator, aw, 1.0, painter.with(dimColor.get(), 70));
        painter.text("Recent events", ax, separator + 3.0, accentColor.get());
        double eventsTop = separator + 4.0 + rowH;
        drawEvents(journal, HunterJournalTab.INFO, ax, eventsTop, aw, ay + ah - eventsTop);
    }

    private void layout(List<HunterInfoRow> rows, double aw) {
        laidOut = rows;
        laidOutGeneration = generation;
        columns = aw >= COLUMN_MIN_WIDTH ? 2 : 1;
        columnWidth = (aw - (columns - 1) * COLUMN_GAP) / columns;
        split = columns == 1 ? rows.size() : balancedSplit(rows);
        labelColumn[0] = 0.0;
        labelColumn[1] = 0.0;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).heading()) continue;
            int c = i < split ? 0 : 1;
            labelColumn[c] = Math.max(labelColumn[c], painter.width(rows.get(i).label()) + 12.0);
        }
        shown = new String[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            HunterInfoRow row = rows.get(i);
            shown[i] = row.heading() ? "" : fit(row.value(), columnWidth - labelColumn[i < split ? 0 : 1]);
        }
    }

    private static int balancedSplit(List<HunterInfoRow> rows) {
        int best = (rows.size() + 1) / 2;
        int bestHeight = Integer.MAX_VALUE;
        for (int i = 1; i < rows.size(); i++) {
            if (!rows.get(i).heading()) continue;
            int height = Math.max(i, rows.size() - i);
            if (height < bestHeight) {
                bestHeight = height;
                best = i;
            }
        }
        return best;
    }

    private void drawEvents(HunterJournal journal, HunterJournalTab tab, double ax, double ay, double aw, double ah) {
        int rows = Math.max(0, (int) (ah / rowH));
        visibleRows = rows;
        int index = tab.ordinal();
        int size = journal.size(tab);
        long total = journal.total(tab);
        if (scrollBack[index] > 0) scrollBack[index] += (int) Math.min(size, total - seen[index]);
        seen[index] = total;
        scrollBack[index] = Math.max(0, Math.min(scrollBack[index], Math.max(0, size - rows)));

        if (size == 0) {
            painter.text("No events yet", ax, ay, dimColor.get());
            return;
        }

        int count = Math.min(rows, size);
        window.clear();
        journal.copy(tab, size - scrollBack[index] - count, count, window);
        double ty = ay;
        for (HunterJournalEntry entry : window) {
            painter.text(entry.time(), ax, ty, dimColor.get());
            painter.text(entry.fitted(generation, lineFitter), ax + timeWidth, ty, entry.tab().color());
            ty += rowH;
        }

        if (size > rows && rows > 0) {
            double thumb = Math.max(12.0, ah * rows / size);
            double thumbY = ay + (ah - thumb) * (1.0 - (double) scrollBack[index] / (size - rows));
            double barX = ax + aw - 3.0;
            painter.rect(barX, ay, 2.0, ah, painter.with(dimColor.get(), 40));
            painter.rect(barX, thumbY, 2.0, thumb, scrollBack[index] > 0 ? accentColor.get() : painter.with(dimColor.get(), 140));
        }
        if (scrollBack[index] > 0) {
            String hint = "-" + scrollBack[index] + " lines";
            double hintW = painter.width(hint) + 8.0;
            double hintX = ax + aw - hintW - SCROLLBAR - 2.0;
            painter.rect(hintX, ay + ah - rowH, hintW, rowH, painter.with(headerColor.get(), 220));
            painter.text(hint, hintX + 4.0, ay + ah - rowH + 1.0, accentColor.get());
        }
    }

    private Color levelColor(HunterInfoRow.Level level) {
        return switch (level) {
            case GOOD -> GOOD;
            case WARN -> WARN;
            case BAD -> BAD;
            default -> textColor.get();
        };
    }

    private String fitLine(String text) {
        return fit(text, lineWidth);
    }

    private String fit(String text, double max) {
        text = CoordinateCensor.apply(text);
        double full = painter.width(text);
        if (full <= max) return text;

        double ellipsis = painter.width("...");
        int length = (int) (text.length() * Math.max(0.0, max - ellipsis) / full);
        while (length > 0 && painter.width(text.substring(0, length)) + ellipsis > max) length--;
        return text.substring(0, length).stripTrailing() + "...";
    }
}
